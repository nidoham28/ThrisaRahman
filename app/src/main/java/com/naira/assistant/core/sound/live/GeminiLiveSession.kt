package com.naira.assistant.core.sound.live

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.Closeable
import java.io.IOException

private const val TAG = "GeminiLiveSession"

/**
 * One Gemini Live WebSocket session.
 *
 * Responsibilities stay narrow: open the socket, send the setup frame, expose server
 * events as a [Flow], and let the caller push audio, activity markers and tool results.
 * Turn-taking, playback and retries belong to
 * [com.naira.assistant.core.sound.GeminiLiveConversation].
 *
 * Uploads go through a bounded channel drained by one coroutine instead of checking
 * OkHttp's queue length: the queue size is not a reliable backpressure signal, while a
 * bounded channel keeps the stream ordered and cannot grow without limit.
 */
internal class GeminiLiveSession(
    private val httpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val apiKey: String,
    private val config: GeminiLiveSessionConfig,
) : Closeable {

    private val events = Channel<GeminiLiveEvent>(Channel.UNLIMITED)
    private val uploads = Channel<String>(UPLOAD_BUFFER)
    private val setupComplete = CompletableDeferred<Unit>()

    private var uploadJob: Job? = null

    @Volatile private var socket: WebSocket? = null

    @Volatile private var closed = false

    /** Server events in arrival order; completes when the socket closes or fails. */
    val incoming: Flow<GeminiLiveEvent> get() = events.consumeAsFlow()

    /** Connects and starts streaming the setup message. */
    fun connect() {
        check(!closed) { "The Gemini Live session is already closed." }
        val request = Request.Builder()
            .url(GeminiLiveProtocol.endpoint(apiKey))
            .build()
        socket = httpClient.newWebSocket(request, Listener())
    }

    /**
     * Connects and waits until the server confirms the setup, opening the microphone
     * only afterwards so no audio is captured for a session that never started.
     *
     * @return the ready session, or null when the handshake failed or timed out.
     */
    suspend fun connectAndAwaitReady(timeoutMillis: Long): GeminiLiveSession? {
        connect()
        return if (awaitReady(timeoutMillis)) this else null
    }

    /**
     * Awaits the `setupComplete` handshake.
     *
     * @return true when the session is ready; false on timeout or rejection.
     */
    private suspend fun awaitReady(timeoutMillis: Long): Boolean =
        withTimeoutOrNull(timeoutMillis) {
            runCatching { setupComplete.await() }.isSuccess
        } ?: false

    /** Queues one base64 PCM16 frame. Ignored once the socket is gone. */
    fun sendAudio(pcmBase64: String) {
        if (closed) return
        uploads.trySend(pcmBase64)
    }

    /** Tells the server the user stopped speaking. */
    fun sendActivityEnd() {
        if (closed) return
        socket?.send(GeminiLiveProtocol.activityEndMessage().toString())
    }

    /** Returns tool results so the model continues the same turn. */
    fun sendToolResponses(responses: List<GeminiLiveFunctionResponse>) {
        if (closed || responses.isEmpty()) return
        socket?.send(GeminiLiveProtocol.toolResponseMessage(responses).toString())
    }

    /** Politely closes the socket; safe to call repeatedly. */
    fun closeGracefully() {
        shutdown(cancel = false)
    }

    /** Drops the connection without a handshake, for a hard cancel. */
    override fun close() {
        shutdown(cancel = true)
    }

    private fun shutdown(cancel: Boolean) {
        if (closed) return
        closed = true
        uploads.close()
        events.close()
        uploadJob?.cancel()
        uploadJob = null
        val active = socket
        socket = null
        if (active != null) {
            if (cancel) runCatching { active.cancel() }
            else runCatching { active.close(CLOSE_NORMAL, "session closed") }
        }
    }

    private inner class Listener : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (closed) {
                webSocket.cancel()
                return
            }
            val setup = GeminiLiveProtocol.setupMessage(config).toString()
            if (!webSocket.send(setup)) {
                fail(webSocket, IOException("Gemini Live rejected the session setup."))
                return
            }
            startUploader(webSocket)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (closed) return
            GeminiLiveProtocol.parseServerMessage(text).forEach { event ->
                if (event is GeminiLiveEvent.SetupComplete) setupComplete.complete(Unit)
                events.trySend(event)
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (closed) return
            val message = buildString {
                append(t.message?.takeIf(String::isNotBlank) ?: "Gemini Live connection failed.")
                response?.let { append(" (HTTP ${it.code} ${it.message})") }
            }
            setupComplete.completeExceptionally(IOException(message, t))
            events.trySend(GeminiLiveEvent.Failure(message))
            close()
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(CLOSE_NORMAL, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (closed) return
            if (!setupComplete.isCompleted) {
                val message = "Gemini Live closed the session before it was ready."
                setupComplete.completeExceptionally(IOException(message))
                events.trySend(GeminiLiveEvent.Failure(message))
            }
            close()
        }

        private fun fail(webSocket: WebSocket, error: IOException) {
            runCatching { webSocket.cancel() }
            setupComplete.completeExceptionally(error)
            events.trySend(GeminiLiveEvent.Failure(error.message ?: "Gemini Live failed."))
            close()
        }
    }

    /** Drains [uploads] in order on the session scope; stop is driven by closing the channel. */
    private fun startUploader(webSocket: WebSocket) {
        if (uploadJob != null) return
        uploadJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val frame = uploads.receiveCatching().getOrNull() ?: break
                if (closed) break
                val sent = webSocket.send(
                    GeminiLiveProtocol.audioInputMessage(frame).toString(),
                )
                if (!sent) {
                    Log.w(TAG, "Gemini Live stopped accepting audio frames.")
                    break
                }
            }
        }
    }

    private companion object {
        /** ~8 s of 100 ms frames: absorbs network spikes without unbounded growth. */
        const val UPLOAD_BUFFER = 80
        const val CLOSE_NORMAL = 1_000
    }
}
