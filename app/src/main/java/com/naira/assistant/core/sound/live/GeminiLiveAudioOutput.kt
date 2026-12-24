package com.naira.assistant.core.sound.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val WRITE_CHUNK_BYTES = 8_192

/**
 * Plays the model's spoken reply as it streams in.
 *
 * Chunks are decoded and written from a dedicated coroutine into one [AudioTrack]
 * opened in `MODE_STREAM`, so the first syllable is heard as soon as the first chunk
 * lands: no file container, no prepare step, no per-turn player churn. The backlog is
 * bounded by dropping the *oldest* audio — staying current with the model matters more
 * than replaying stale speech.
 *
 * [interrupt] releases the track immediately, which is what barge-in needs.
 */
internal class GeminiLiveAudioOutput(
    context: Context,
    private val scope: CoroutineScope,
) : Closeable {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    private var track: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    @Volatile
    private var drainJob: Job? = null

    private val lock = Any()
    private val pendingFrames = ArrayDeque<ByteArray>()
    private val closed = AtomicBoolean(false)

    /** Frames written to the current track; reset whenever a new track is opened. */
    private val framesWritten = AtomicLong(0)

    private val _speaking = MutableStateFlow(false)

    /** True while audio is queued, being written, or still draining from the track. */
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    /** Queues one base64 PCM16 chunk from the model. */
    fun enqueue(pcmBase64: String) {
        if (closed.get()) return
        val bytes = runCatching { Base64.decode(pcmBase64, Base64.DEFAULT) }.getOrNull()
        if (bytes == null || bytes.isEmpty()) return
        synchronized(lock) {
            if (pendingFrames.size >= MAX_PENDING_FRAMES) pendingFrames.removeFirst()
            pendingFrames.addLast(bytes)
        }
        ensureDrainLoop()
    }

    private fun ensureDrainLoop() {
        if (drainJob?.isActive == true) return
        drainJob = scope.launch(Dispatchers.IO) {
            try {
                var lastHead = -1
                var stalledSince = 0L
                while (isActive && !closed.get()) {
                    val frame = synchronized(lock) {
                        if (pendingFrames.isEmpty()) null else pendingFrames.removeFirst()
                    }
                    if (frame != null) {
                        stalledSince = 0L
                        lastHead = -1
                        val sink = ensureTrack() ?: return@launch
                        writeFully(sink, frame)
                        _speaking.value = true
                        continue
                    }
                    // Queue is empty, but the AudioTrack's hardware buffer may still
                    // hold frames that have not been heard yet. Keep `speaking` true
                    // until the playback head reaches what was written, so the UI
                    // never goes idle while the tail of the reply is still audible.
                    val total = framesWritten.get()
                    val sink = synchronized(lock) { track }
                    if (sink == null || total <= 0L) {
                        _speaking.value = false
                        return@launch
                    }
                    val head = runCatching { sink.playbackHeadPosition }.getOrDefault(total.toInt())
                    if (head >= total) {
                        _speaking.value = false
                        return@launch
                    }
                    // A stalled head (e.g. focus lost / audio route change) must not
                    // pin the UI in Speaking forever.
                    if (head == lastHead) {
                        if (stalledSince == 0L) stalledSince = System.currentTimeMillis()
                        if (System.currentTimeMillis() - stalledSince > STALL_TIMEOUT_MILLIS) {
                            _speaking.value = false
                            return@launch
                        }
                    } else {
                        lastHead = head
                        stalledSince = 0L
                    }
                    delay(15)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e(TAG, "Gemini Live playback failed", failure)
            } finally {
                if (!closed.get()) _speaking.value = false
                drainJob = null
                // A chunk may have been enqueued while this loop was finishing; make
                // sure it cannot be stranded in the queue with no drain job running.
                if (!closed.get() && synchronized(lock) { pendingFrames.isNotEmpty() }) {
                    ensureDrainLoop()
                }
            }
        }
    }

    private suspend fun writeFully(sink: AudioTrack, frame: ByteArray) {
        var offset = 0
        while (offset < frame.size && !closed.get()) {
            val written = sink.write(
                frame,
                offset,
                minOf(WRITE_CHUNK_BYTES, frame.size - offset),
                AudioTrack.WRITE_BLOCKING,
            )
            when {
                written < 0 -> error("Gemini Live playback failed (code $written).")
                written == 0 -> delay(5)
                else -> {
                    offset += written
                    // 16-bit mono: 2 bytes per frame.
                    framesWritten.addAndGet((written / 2).toLong())
                }
            }
        }
    }

    /** Opens (or re-opens) the streaming track, requesting audio focus once. */
    private fun ensureTrack(): AudioTrack? = synchronized(lock) {
        if (closed.get()) return null
        track?.let { existing ->
            if (existing.state == AudioTrack.STATE_INITIALIZED) return existing
        }

        releaseTrackLocked()
        val minBuffer = AudioTrack.getMinBufferSize(
            GeminiLiveSpec.OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            Log.e(TAG, "Gemini Live playback is unavailable on this device.")
            return null
        }

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        requestAudioFocus(attributes)

        val created = AudioTrack(
            attributes,
            AudioFormat.Builder()
                .setSampleRate(GeminiLiveSpec.OUTPUT_SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            maxOf(minBuffer, WRITE_CHUNK_BYTES) * 2,
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        if (created.state != AudioTrack.STATE_INITIALIZED) {
            created.release()
            Log.e(TAG, "Gemini Live playback track could not be initialized.")
            return null
        }
        created.play()
        track = created
        created
    }

    private fun requestAudioFocus(attributes: AudioAttributes) {
        val manager = audioManager ?: return
        if (focusRequest != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    interrupt()
                }
            }, Handler(Looper.getMainLooper()))
            .build()
        runCatching { manager.requestAudioFocus(request) }
        focusRequest = request
    }

    /**
     * Drops queued audio and releases the track.
     *
     * Releasing instead of pausing guarantees the speaker goes silent in the same frame
     * as the barge-in, and the next chunk transparently opens a fresh track.
     */
    fun interrupt() {
        synchronized(lock) {
            pendingFrames.clear()
            releaseTrackLocked()
        }
        _speaking.value = false
    }

    private fun releaseTrackLocked() {
        framesWritten.set(0L)
        val existing = track ?: return
        track = null
        runCatching { existing.pause() }
        runCatching { existing.flush() }
        runCatching { existing.stop() }
        runCatching { existing.release() }
    }

    /** True while chunks are queued or the track is still playing. */
    fun isSpeaking(): Boolean = _speaking.value ||
        synchronized(lock) { pendingFrames.isNotEmpty() }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        drainJob?.cancel()
        drainJob = null
        synchronized(lock) {
            pendingFrames.clear()
            releaseTrackLocked()
        }
        focusRequest?.let { request -> runCatching { audioManager?.abandonAudioFocusRequest(request) } }
        focusRequest = null
        _speaking.value = false
    }

    private companion object {
        const val TAG = "GeminiLiveAudio"

        /** ~2 s of audio at 24 kHz mono PCM16: enough to ride out a jitter spike. */
        const val MAX_PENDING_FRAMES = 40

        /** If the playback head stops moving for this long, stop reporting speaking. */
        const val STALL_TIMEOUT_MILLIS = 2_000L
    }
}
