package com.naira.assistant.core.sound

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.naira.assistant.ai.AssistantApiService
import com.naira.assistant.core.config.API_KEYS
import com.naira.assistant.domain.settings.SpeechSettingsStorage
import com.k2fsa.sherpa.onnx.mithi.MithiEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

enum class SpeechEngine(val label: String, val description: String) {
    ADVANCED("Advanced", "Gemini TTS"),
    NEKO("Neko", "Offline Neko Speak (Charvi)")
}

/**
 * Speaks with the user's selected offline (Mithi / Neko Speak) or Gemini TTS engine.
 *
 * For the Gemini engine, [prefetch] starts generating the next sentence's audio while
 * the current one plays, so playback flows back-to-back, and the raw PCM is
 * streamed straight into an [AudioTrack] (no WAV container, no MediaPlayer
 * prepare step) so the first sentence starts within ~20 ms of arriving.
 */
class TextToSpeech(
    context: Context,
    /** BCP-47 tag the local engine should speak (e.g. "bn-BD", "en-US"). */
    private val language: String = "en-US",
) : Closeable {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val speechSettings = SpeechSettingsStorage(appContext)
    private val assistantApi = AssistantApiService(appContext)

    private val playbackLock = Any()
    private var activePlayback: PcmPlayback? = null
    private var activeSpeechJob: Job? = null

    // Offline Mithi Tiny (Neko Speak "Charvi") engine, created lazily on first use.
    private var mithiEngine: MithiEngine? = null
    private val mithiLock = Any()
    private val mithiSynthLock = Mutex()

    /** Generates speech off the caller, so [prefetch] works while playback runs. */
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Single-slot cache for the Gemini TTS prefetch (see [prefetch]). */
    private var prefetched: Prefetch? = null

    @Volatile private var closed = false

    /** Generates speech remotely with Gemini, then plays it through Android audio playback. */
    suspend fun speak(text: String, onPlaybackStarted: () -> Unit): Result<Unit> {
        var requestJob: Job? = null
        return try {
            require(text.isNotBlank()) { "Text cannot be blank" }
            check(!closed) { "TTS has already been closed" }

            val job = currentCoroutineContext()[Job]
            requestJob = job
            synchronized(playbackLock) {
                activeSpeechJob?.takeIf { it !== job }?.cancel()
                stopPlaybackLocked()
                activeSpeechJob = job
            }

            when (runCatching { SpeechEngine.valueOf(speechSettings.getEngine()) }
                .getOrDefault(SpeechEngine.NEKO)) {
                SpeechEngine.ADVANCED -> {
                    val apiKey = API_KEYS(appContext).trim()
                    check(apiKey.isNotEmpty()) {
                        "Add a Gemini API key in Settings → Providers & API Keys → API Keys to use Gemini TTS."
                    }
                    val geminiVoice = speechSettings.getGeminiTtsVoice()
                    val prefetchedSpeech = takePrefetch(text, prefetchVoiceKey(SpeechEngine.ADVANCED, geminiVoice))
                    val pcm = prefetchedSpeech?.audio
                        ?: generateGeminiSpeech(apiKey, text.trim(), geminiVoice)
                    coroutineContext.ensureActive()
                    check(!closed) { "TTS has already been closed" }
                    playPcm(pcm, onPlaybackStarted)
                }
                SpeechEngine.NEKO -> {
                    val prefetchedSpeech = takePrefetch(text, prefetchVoiceKey(SpeechEngine.NEKO, ""))
                    val pcm = prefetchedSpeech?.audio ?: generateMithiSpeech(text.trim())
                    coroutineContext.ensureActive()
                    check(!closed) { "TTS has already been closed" }
                    playPcm(pcm, onPlaybackStarted)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            synchronized(playbackLock) {
                if (activeSpeechJob === requestJob) activeSpeechJob = null
            }
        }
    }

    /**
     * Starts generating audio for an upcoming utterance in the background so
     * [speak] can start playing it the moment the previous sentence ends.
     * A no-op when the slot already holds the same text. Cancelled by [stop]/[close].
     *
     * Every engine is prefetched: Gemini streams PCM and offline Mithi synthesis
     * runs off the caller so playback can start immediately.
     */
    fun prefetch(text: String) {
        if (closed) return
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val engine = runCatching { SpeechEngine.valueOf(speechSettings.getEngine()) }
            .getOrDefault(SpeechEngine.NEKO)

        synchronized(playbackLock) {
            if (closed) return
            val voice = when (engine) {
                SpeechEngine.ADVANCED -> speechSettings.getGeminiTtsVoice()
                else -> ""
            }
            if (prefetched?.text == trimmed && prefetched?.voice == prefetchVoiceKey(engine, voice)) return
            prefetched?.pcm?.cancel()
            val pending = prefetchScope.async {
                when (engine) {
                    SpeechEngine.ADVANCED -> {
                        val apiKey = API_KEYS(appContext).trim()
                        check(apiKey.isNotEmpty()) { "Gemini TTS API key is missing." }
                        PrefetchedSpeech(
                            audio = generateGeminiSpeech(apiKey, trimmed, voice),
                            format = PrefetchedSpeech.Format.PCM,
                        )
                    }
                    SpeechEngine.NEKO -> PrefetchedSpeech(
                        audio = generateMithiSpeech(trimmed),
                        format = PrefetchedSpeech.Format.PCM,
                    )
                }
            }
            prefetched = Prefetch(
                text = trimmed,
                voice = prefetchVoiceKey(engine, voice),
                pcm = pending,
            )
        }
    }

    /** Stops any current Gemini request or audio playback, and drops the prefetch. */
    fun stop() {
        synchronized(playbackLock) {
            activeSpeechJob?.cancel(CancellationException("Speech stopped"))
            activeSpeechJob = null
            stopPlaybackLocked()
            prefetched?.pcm?.cancel()
            prefetched = null
        }
        mithiEngine?.stop()
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
        prefetchScope.cancel()
        synchronized(mithiLock) {
            mithiEngine?.release()
            mithiEngine = null
        }
        assistantApi.close()
    }

    // ------------------------------------------------------------------ Gemini engine

    private suspend fun generateGeminiSpeech(
        apiKey: String,
        text: String,
        voice: String,
    ): ByteArray =
        withContext(Dispatchers.IO) {
            val output = ByteArrayOutputStream()
            assistantApi.generateSpeech(
                apiKey = apiKey,
                text = text,
                model = speechSettings.getGeminiTtsModel(),
                voiceName = voice,
            ).collect { chunk ->
                require(chunk.format == me.rerere.tts.model.AudioFormat.PCM) {
                    "Gemini TTS returned unsupported audio format: ${chunk.format}"
                }
                output.write(chunk.data)
            }
            output.toByteArray()
        }

    // ------------------------------------------------------------------ Neko (Mithi Tiny)

    /**
     * Runs the bundled offline Mithi Tiny model with the female Charvi voice and
     * returns 24 kHz mono 16-bit PCM, the same format [playPcm] consumes.
     */
    private suspend fun generateMithiSpeech(text: String): ByteArray =
        withContext(Dispatchers.IO) {
            // The engine is single-threaded (shared stop flag + session handles), and
            // prefetch may overlap with speak, so serialize synthesis.
            mithiSynthLock.withLock {
                val engine = synchronized(mithiLock) {
                    mithiEngine ?: MithiEngine(appContext).also { mithiEngine = it }
                }
                val samples = engine.synthesize(
                    text = text,
                    language = mithiLanguageCode(language),
                    voice = MithiEngine.DEFAULT_VOICE,
                )
                check(samples.isNotEmpty()) { "Neko Speak returned no audio." }
                floatToPcm16(samples)
            }
        }

    private fun mithiLanguageCode(tag: String): String {
        val primary = tag.substringBefore('-').lowercase(Locale.ROOT)
        return if (primary in MithiEngine.LANGUAGES) primary else MithiEngine.DEFAULT_LANGUAGE
    }

    private fun floatToPcm16(samples: FloatArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val clamped = samples[i].coerceIn(-1f, 1f)
            val value = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
            bytes[i * 2] = (value and 0xFF).toByte()
            bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    /**
     * Cache key for a prefetched utterance. It covers the engine plus every
     * setting the generated audio depends on, so a settings change between the
     * prefetch and the playback can never reuse stale audio.
     */
    private fun prefetchVoiceKey(engine: SpeechEngine, voice: String): String = when (engine) {
        SpeechEngine.ADVANCED ->
            "${engine.name}|$voice|${speechSettings.getGeminiTtsModel()}"
        SpeechEngine.NEKO -> "${engine.name}|${mithiLanguageCode(language)}"
    }

    /** Returns the prefetched audio for [text] if one matches, consuming the slot. */
    private suspend fun takePrefetch(text: String, voiceKey: String): PrefetchedSpeech? {
        val candidate = synchronized(playbackLock) {
            val p = prefetched
            prefetched = null
            p
        }
        if (candidate == null || candidate.text != text.trim() || candidate.voice != voiceKey) {
            candidate?.pcm?.cancel()
            return null
        }
        return try {
            candidate.pcm.await()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            null // the prefetch failed; generate fresh so [speak] reports the real error
        }
    }

    private class Prefetch(
        val text: String,
        val voice: String,
        val pcm: Deferred<PrefetchedSpeech>,
    )

    /** Audio generated ahead of playback, tagged with the container it is encoded in. */
    private class PrefetchedSpeech(
        val audio: ByteArray,
        val format: Format,
    ) {
        enum class Format { PCM, MP3 }
    }

    // ------------------------------------------------------------------ audio playback

    /** Gemini 2.5+ TTS and Mithi both return 24 kHz mono 16-bit PCM. */
    private companion object {
        const val SAMPLE_RATE = 24_000
        const val WRITE_CHUNK_BYTES = 8_192
    }

    private suspend fun playPcm(pcm: ByteArray, onPlaybackStarted: () -> Unit) {
        val playback = PcmPlayback(pcm)
        synchronized(playbackLock) {
            check(!closed) { "TTS has already been closed" }
            activePlayback = playback
        }
        try {
            playback.start()
            playback.await(onPlaybackStarted)
        } catch (e: CancellationException) {
            synchronized(playbackLock) {
                if (activePlayback === playback) stopPlaybackLocked()
            }
            throw e
        } finally {
            synchronized(playbackLock) {
                if (activePlayback === playback) activePlayback = null
            }
            playback.release()
        }
    }

    private fun stopPlaybackLocked() {
        val playback = activePlayback ?: return
        activePlayback = null
        playback.release()
        playback.done.complete(Unit)
    }

    /**
     * Streams raw PCM into an [AudioTrack] instead of wrapping it in a WAV and
     * handing it to MediaPlayer. [AudioTrack] in MODE_STREAM starts playing the
     * moment the first chunk is written - no prepareAsync round trip - so the
     * gap between two prefetched sentences drops to a few milliseconds.
     *
     * Writes are non-blocking and interleaved with [ensureActive] checks, so
     * [release] from any thread cancels playback immediately without waiting
     * for a blocking write to return.
     */
    private inner class PcmPlayback(private val pcm: ByteArray) {
        val done = CompletableDeferred<Unit>()
        private val focusLost = AtomicBoolean(false)
        private val finished = AtomicBoolean(false)
        private var focusRequest: AudioFocusRequest? = null
        @Volatile
        private var track: AudioTrack? = null

        fun start() {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBuf > 0) { "Audio playback is unavailable on this device." }
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener({ change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                    ) {
                        focusLost.set(true)
                        synchronized(playbackLock) {
                            track?.pause()
                        }
                    }
                }, Handler(Looper.getMainLooper()))
                .build()
            check(audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                "Audio focus is unavailable for speech playback."
            }
            focusRequest = request
            synchronized(playbackLock) {
                check(!focusLost.get()) { "Audio focus was lost before speech playback started." }
                track = AudioTrack(
                    audioAttributes,
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    maxOf(minBuf, WRITE_CHUNK_BYTES) * 2,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                ).apply { play() } // starts at once; plays silence until the first write lands
            }
        }

        suspend fun await(onPlaybackStarted: () -> Unit) = withContext(Dispatchers.IO) {
            val t = track ?: error("Playback was not started.")
            var offset = 0
            var notifiedPlaybackStarted = false
            while (offset < pcm.size) {
                currentCoroutineContext().ensureActive()
                check(!focusLost.get()) { "Speech playback stopped because audio focus was lost." }
                val written = t.write(
                    pcm, offset, minOf(WRITE_CHUNK_BYTES, pcm.size - offset), AudioTrack.WRITE_NON_BLOCKING
                )
                when {
                    written < 0 -> error("Audio playback failed (code $written).")
                    written == 0 -> delay(10) // buffer full - let it drain a little
                    else -> {
                        offset += written
                        if (!notifiedPlaybackStarted) {
                            onPlaybackStarted()
                            notifiedPlaybackStarted = true
                        }
                    }
                }
            }
            val totalFrames = pcm.size / 2
            // Wait for the AudioTrack to finish playing the queued frames. The head
            // position is the write cursor, so it must reach totalFrames before we
            // consider the utterance complete. On devices where stop() resets that
            // counter to 0, the completion marker (set before the wait) tells us the
            // track reached the end instead of spinning until the deadline.
            runCatching {
                t.setNotificationMarkerPosition(totalFrames)
                t.setPlaybackPositionUpdateListener(
                    object : AudioTrack.OnPlaybackPositionUpdateListener {
                        override fun onMarkerReached(track: AudioTrack?) { finished.set(true) }
                        override fun onPeriodicNotification(track: AudioTrack?) = Unit
                    },
                    Handler(Looper.getMainLooper()),
                )
            }
            val deadlineMs = System.currentTimeMillis() + (totalFrames * 1000L / SAMPLE_RATE) + 2_000
            while (System.currentTimeMillis() < deadlineMs) {
                currentCoroutineContext().ensureActive()
                check(!focusLost.get()) { "Speech playback stopped because audio focus was lost." }
                val head = runCatching { t.playbackHeadPosition }.getOrDefault(totalFrames)
                if (head >= totalFrames || finished.get()) break
                delay(20)
            }
            // Stop only after the queue has drained (or the safety deadline fired).
            runCatching { t.stop() }
            done.complete(Unit)
        }

        fun release() {
            synchronized(playbackLock) {
                val activeTrack = track
                track = null
                activeTrack?.runCatching {
                    pause()
                    flush()
                    release()
                }
                focusRequest?.let(audioManager::abandonAudioFocusRequest)
                focusRequest = null
            }
        }
    }
}
