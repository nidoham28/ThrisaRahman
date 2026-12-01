package com.naira.assistant.core.sound.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable

private const val TAG = "GeminiLiveAudio"
private const val BYTES_PER_SAMPLE = 2

/**
 * Microphone capture for Gemini Live: mono 16-bit PCM streamed at 16 kHz.
 *
 * Audio is pushed as it is read instead of being buffered for a whole utterance, which
 * is what makes the live session feel immediate. Capture runs on [Dispatchers.IO] so the
 * blocking [AudioRecord.read] never touches the main thread.
 */
internal class GeminiLiveAudioInput(
    context: Context,
    private val scope: CoroutineScope,
) : Closeable {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    private var record: AudioRecord? = null
    private var captureJob: Job? = null
    @Volatile private var closed = false

    private val _active = MutableStateFlow(false)

    /** True while the microphone is open and streaming frames. */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    /**
     * Opens the microphone and streams base64 PCM frames to [onAudio].
     *
     * [onAudio] runs on the capture dispatcher, so it must not block —
     * [GeminiLiveSession.sendAudio] only enqueues into the socket.
     */
    @SuppressLint("MissingPermission")
    fun start(onAudio: (String) -> Unit) {
        if (closed || captureJob?.isActive == true) return
        requireMicrophonePermission()

        captureJob = scope.launch(Dispatchers.IO) {
            val sampleRate = GeminiLiveSpec.INPUT_SAMPLE_RATE
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuffer <= 0) error("This device cannot record audio for Gemini Live.")
            // ~100 ms per frame keeps latency low without flooding the socket.
            val frameBytes = (sampleRate / 10) * BYTES_PER_SAMPLE
            val recorder = createRecorder(sampleRate, maxOf(minBuffer, frameBytes))
            record = recorder

            try {
                routeAudioToCommunication()
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    error("The microphone could not start for Gemini Live.")
                }
                _active.value = true

                val buffer = ByteArray(frameBytes)
                while (isActive && !closed) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    when {
                        read > 0 -> onAudio(
                            Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP),
                        )
                        read < 0 -> error("Audio recording failed (code $read).")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (isActive && !closed) {
                    Log.e(TAG, "Gemini Live capture failed", failure)
                    throw failure
                }
            } finally {
                _active.value = false
                releaseRecorder()
            }
        }
    }

    private fun requireMicrophonePermission() {
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            error("Microphone permission is required for Gemini Live.")
        }
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(sampleRate: Int, bufferSize: Int): AudioRecord {
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize * 2,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("This device cannot record audio for Gemini Live.")
        }
        return recorder
    }

    /** Puts the device in communication mode so echo cancellation applies to the mic. */
    private fun routeAudioToCommunication() {
        val manager = audioManager ?: return
        runCatching { manager.mode = AudioManager.MODE_IN_COMMUNICATION }
    }

    /** Stops capturing but keeps the instance reusable for the next turn. */
    fun stop() {
        captureJob?.cancel()
        captureJob = null
        _active.value = false
        releaseRecorder()
    }

    private fun releaseRecorder() {
        val recorder = record ?: return
        record = null
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
        audioManager?.let { manager ->
            runCatching {
                if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) {
                    manager.mode = AudioManager.MODE_NORMAL
                }
            }
        }
    }
}
