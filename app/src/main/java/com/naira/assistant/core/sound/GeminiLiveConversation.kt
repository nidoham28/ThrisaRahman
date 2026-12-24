package com.naira.assistant.core.sound

import android.content.Context
import android.util.Log
import com.naira.assistant.core.sound.live.GeminiLiveAudioInput
import com.naira.assistant.core.sound.live.GeminiLiveAudioOutput
import com.naira.assistant.core.sound.live.GeminiLiveEvent
import com.naira.assistant.core.sound.live.GeminiLiveFunctionDeclaration
import com.naira.assistant.core.sound.live.GeminiLiveFunctionResponse
import com.naira.assistant.core.sound.live.GeminiLiveSession
import com.naira.assistant.core.sound.live.GeminiLiveSessionConfig
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.domain.settings.SpeechSettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import java.io.Closeable
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "GeminiLiveVoice"

/**
 * Hands-free Gemini Live conversation: microphone audio goes straight into one
 * bidirectional session and the model's spoken reply is played as it streams back.
 *
 * This replaces the [VoiceConversation] pipeline for the duration of a session — no
 * separate speech-to-text, no re-prompt of the chat model, no text-to-speech — so a turn
 * completes in roughly one round trip instead of three. The live model owns the
 * conversation, so the regular chat transcript is left untouched.
 *
 * Tool calls still go through [executeTool], the same registry, validation and permission
 * policy the pipeline path uses, so device actions keep working.
 */
class GeminiLiveConversation(
    context: Context,
    private val scope: CoroutineScope,
    /** Returns the Gemini API key, or null when the account has not configured one. */
    private val apiKeyProvider: suspend () -> String?,
    /** System instruction shared with the pipeline path. */
    private val instructionsProvider: suspend () -> String,
    /** Function declarations the live model may call. */
    private val functionDeclarations: () -> List<GeminiLiveFunctionDeclaration>,
    /** Executes one function call through the app tool policy. */
    private val executeTool: suspend (FunctionCall) -> JsonObject,
    /** Notified with the user's utterance once the server-transcribed turn completes. */
    private val onUserTranscript: (String) -> Unit = {},
    /** Notified with the model's own transcript when its spoken turn finishes. */
    private val onAssistantTranscript: (String) -> Unit = {},
) : VoiceSessionController {

    private val appContext = context.applicationContext
    private val speechSettings = SpeechSettingsStorage(appContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // A live session is a long-lived socket: reads must never time out.
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private var input: GeminiLiveAudioInput? = null
    private var output: GeminiLiveAudioOutput? = null
    private var playbackStateJob: Job? = null
    private var session: GeminiLiveSession? = null
    private var eventJob: Job? = null
    private var conversationJob: Job? = null
    private val callIds = AtomicLong(0)

    private val inputTranscript = StringBuilder()
    private val assistantTranscript = StringBuilder()

    /** True between the start of a user utterance and the end of the model's reply. */
    private val turnActive = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)

    /** True while the microphone must stay closed (the model is speaking). */
    @Volatile private var muted = false

    override suspend fun prepare() = Unit

    override fun onMicTap() {
        when (val current = _state.value) {
            is VoiceState.Idle, is VoiceState.Error -> start(false)
            // Mid-utterance: flush it so the model answers immediately.
            is VoiceState.Listening -> if (current.partial.isBlank()) stop() else endTurn()
            is VoiceState.Preparing, is VoiceState.Transcribing -> stop()
            // Mid-answer: cut the model off and go back to listening.
            is VoiceState.Thinking, is VoiceState.Speaking -> interruptTurn()
            is VoiceState.WakeWordListening -> stop()
        }
    }

    override fun start(afterWakeWord: Boolean) {
        if (closed.get() || conversationJob?.isActive == true) return
        conversationJob = scope.launch {
            try {
                converse()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e(TAG, "Gemini Live conversation failed", failure)
                reportError(failure.message ?: "Gemini Live couldn't start.")
            } finally {
                tearDown()
                if (_state.value !is VoiceState.Error) _state.value = VoiceState.Idle
            }
        }
    }

    override fun stop() {
        // Release the microphone first: the service may hold it while the loop is
        // still unwinding, and a stale capture would keep the mic indicator on.
        input?.stop()
        conversationJob?.cancel()
        conversationJob = null
        tearDown()
        _state.value = VoiceState.Idle
    }

    override fun reportError(message: String) {
        _state.value = VoiceState.Error(message)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stop()
        httpClient.dispatcher.executorService.shutdown()
        httpClient.connectionPool.evictAll()
    }

    // ---- session lifecycle ----

    /**
     * Opens the session and keeps the microphone streaming until the user leaves.
     *
     * A live session has no discrete application-driven turns: audio flows up, audio
     * flows back, and the server performs turn detection. The only loop needed here is
     * recovery — a reconnect gets a fresh socket with the same configuration.
     */
    private suspend fun converse() {
        var attempts = 0
        while (conversationJob?.isActive == true) {
            val apiKey = apiKeyProvider()?.trim().orEmpty()
            if (apiKey.isEmpty()) {
                reportError("Add a Gemini API key in Settings → Providers & API keys to use Gemini Live.")
                return
            }

            _state.value = VoiceState.Preparing
            val live = GeminiLiveSession(httpClient, scope, apiKey, buildConfig())
            session = live

            if (live.connectAndAwaitReady(CONNECT_TIMEOUT_MILLIS) == null) {
                live.close()
                session = null
                attempts++
                if (attempts >= MAX_CONNECT_ATTEMPTS) {
                    reportError("Couldn't start Gemini Live. Check the network and the Gemini API key.")
                    return
                }
                delay(RETRY_BACKOFF_MILLIS * attempts)
                continue
            }

            attempts = 0
            startPlayback()
            startCapture()
            _state.value = VoiceState.Listening()
            eventJob = scope.launch { consumeEvents(live) }

            eventJob?.join()
            tearDown()
            if (closed.get() || conversationJob?.isActive != true) return

            attempts++
            if (attempts > MAX_RECONNECT_ATTEMPTS) {
                reportError("Gemini Live kept disconnecting. Try again in a moment.")
                return
            }
            delay(RETRY_BACKOFF_MILLIS * attempts)
        }
    }

    /** Built per connection so a settings change applies on the next reconnect. */
    private suspend fun buildConfig(): GeminiLiveSessionConfig =
        GeminiLiveSessionConfig(
            model = speechSettings.getLiveModel(),
            voiceName = speechSettings.getLiveVoice(),
            systemInstruction = instructionsProvider(),
            functions = functionDeclarations(),
        )

    private fun startPlayback() {
        muted = false
        val player = GeminiLiveAudioOutput(appContext, scope)
        output = player
        playbackStateJob = scope.launch {
            player.speaking.collect { speaking ->
                if (speaking) {
                    muted = true
                    if (_state.value !is VoiceState.Thinking) _state.value = VoiceState.Speaking
                } else {
                    muted = false
                    if (_state.value is VoiceState.Speaking) _state.value = VoiceState.Listening()
                }
            }
        }
    }

    private fun startCapture() {
        input = GeminiLiveAudioInput(appContext, scope).also { microphone ->
            microphone.start { frame ->
                // Muted while the model speaks: barge-in stays an explicit mic tap, so
                // the model cannot interrupt itself through speaker echo.
                if (!muted) session?.sendAudio(frame)
            }
        }
    }

    /** User pressed stop mid-answer: silence the model and resume listening. */
    private fun interruptTurn() {
        output?.interrupt()
        resetTurn()
        _state.value = VoiceState.Listening()
    }

    /** User pressed stop mid-utterance: flush it so the model answers now. */
    private fun endTurn() {
        session?.sendActivityEnd()
        _state.value = VoiceState.Transcribing
    }

    private fun resetTurn() {
        turnActive.set(false)
        inputTranscript.setLength(0)
        assistantTranscript.setLength(0)
    }

    private fun tearDown() {
        playbackStateJob?.cancel()
        playbackStateJob = null
        input?.close()
        input = null
        output?.close()
        output = null
        eventJob?.cancel()
        eventJob = null
        session?.close()
        session = null
        resetTurn()
        muted = false
    }

    // ---- server events ----

    private suspend fun consumeEvents(live: GeminiLiveSession) {
        try {
            live.incoming.collect { event -> handleEvent(live, event) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.e(TAG, "Gemini Live event stream failed", failure)
            if (_state.value !is VoiceState.Error) {
                reportError(failure.message ?: "Gemini Live stopped unexpectedly.")
            }
        }
    }

    private suspend fun handleEvent(live: GeminiLiveSession, event: GeminiLiveEvent) {
        when (event) {
            GeminiLiveEvent.SetupComplete -> Unit

            is GeminiLiveEvent.Audio -> output?.enqueue(event.pcmBase64)

            is GeminiLiveEvent.InputTranscript -> {
                if (!turnActive.getAndSet(true)) inputTranscript.setLength(0)
                inputTranscript.append(event.text)
                if (_state.value is VoiceState.Listening) {
                    _state.value = VoiceState.Listening(
                        partial = inputTranscript.toString().trim(),
                    )
                }
            }

            is GeminiLiveEvent.OutputTranscript -> assistantTranscript.append(event.text)

            GeminiLiveEvent.Interrupted -> {
                // The server already cut the model off; drop anything still queued and
                // treat the interrupted turn as finished so transcripts do not bleed
                // into the next one.
                output?.interrupt()
                resetTurn()
                _state.value = VoiceState.Listening()
            }

            GeminiLiveEvent.GenerationComplete -> Unit

            GeminiLiveEvent.TurnComplete -> onTurnComplete()

            is GeminiLiveEvent.ToolCall -> runToolCalls(live, event)

            is GeminiLiveEvent.GoAway -> {
                // Recover quietly: the loop below opens a fresh session. Reporting an
                // error here would flash a scary message for a routine expiry.
                Log.i(TAG, "Gemini Live session expiring in ${event.timeLeftSeconds}s; reconnecting.")
                live.closeGracefully()
            }

            is GeminiLiveEvent.Failure -> if (_state.value !is VoiceState.Error) {
                reportError(event.message)
            }
        }
    }

    private fun onTurnComplete() {
        val heard = inputTranscript.toString().trim()
        val spoken = assistantTranscript.toString().trim()
        resetTurn()

        if (heard.isNotEmpty()) onUserTranscript(heard)
        if (spoken.isNotEmpty()) onAssistantTranscript(spoken)
        // Playback may still be draining; the player reports Speaking until it ends.
        if (output?.isSpeaking() != true && _state.value !is VoiceState.Error) {
            _state.value = VoiceState.Listening()
        }
    }

    /** Runs the model's function calls through the app tool policy and answers the session. */
    private suspend fun runToolCalls(live: GeminiLiveSession, event: GeminiLiveEvent.ToolCall) {
        _state.value = VoiceState.Thinking
        // A tool round trip is not a new user utterance.
        inputTranscript.setLength(0)
        turnActive.set(false)

        val responses = event.calls.map { call ->
            val payload = try {
                // Tool executors touch the filesystem, network and device APIs, so they
                // must never run on the main dispatcher the session scope uses.
                withContext(Dispatchers.IO) {
                    executeTool(
                        FunctionCall(
                            id = call.id.takeIf(String::isNotBlank) ?: nextCallId(),
                            name = call.name,
                            args = call.args,
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e(TAG, "Gemini Live tool '${call.name}' failed", failure)
                toolFailure(call.name, failure)
            }
            GeminiLiveFunctionResponse(id = call.id, name = call.name, response = payload)
        }
        live.sendToolResponses(responses)
        // The model may already be speaking again by the time the tool finishes;
        // only fall back to Listening when no audio is playing.
        if (_state.value is VoiceState.Thinking) {
            _state.value = if (output?.isSpeaking() == true) {
                VoiceState.Speaking
            } else {
                VoiceState.Listening()
            }
        }
    }

    private fun nextCallId(): String = "live-call-${callIds.incrementAndGet()}"

    private fun toolFailure(toolName: String, failure: Exception): JsonObject = buildJsonObject {
        put("success", false)
        put(
            "error",
            "Tool '$toolName' failed: " +
                (failure.message?.takeIf(String::isNotBlank)
                    ?: failure::class.simpleName.orEmpty()),
        )
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 20_000L
        const val RETRY_BACKOFF_MILLIS = 800L
        const val MAX_CONNECT_ATTEMPTS = 2
        const val MAX_RECONNECT_ATTEMPTS = 3
    }
}
