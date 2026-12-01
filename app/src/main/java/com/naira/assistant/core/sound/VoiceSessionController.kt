package com.naira.assistant.core.sound

import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable

/**
 * The two interchangeable speech pipelines the app can run.
 *
 * - [PIPELINE]: speech-to-text → chat model → text-to-speech. Every turn is three
 *   separate round trips, but the assistant can use the full tool registry and the
 *   regular chat history.
 * - [LIVE]: one bidirectional session where audio goes in and audio comes out. Latency is
 *   far lower because nothing is transcribed, re-prompted, and re-synthesised, but the
 *   model must be a Live model and the conversation is its own session.
 */
enum class VoicePipeline(val label: String) {
    PIPELINE("Speech pipeline (STT → LLM → TTS)"),
    LIVE("Gemini Live (speech-to-speech)"),
}

/**
 * The contract [com.naira.assistant.presentation.main.WakeWordForegroundService] drives,
 * so the background service does not care which pipeline is active.
 */
interface VoiceSessionController : Closeable {

    /** Current state, rendered by the UI and the foreground notification. */
    val state: StateFlow<VoiceState>

    /** True once the controller is ready to handle [onMicTap]. */
    suspend fun prepare()

    /** Starts, finishes a turn, stops, or interrupts the conversation. */
    fun onMicTap()

    /** Starts a conversation immediately (used after the wake word fires). */
    fun start(afterWakeWord: Boolean = false)

    /** Ends the conversation and returns to the idle state. */
    fun stop()

    /** Reports a user-facing failure. */
    fun reportError(message: String)
}
