package me.rerere.ai.provider.stream

import me.rerere.ai.ui.StreamChunk

/**
 * Stateful, transport-agnostic decoder for a single Provider response stream.
 * Each response stream must create its own instance.
 */
interface StreamChunkDecoder {
    /** Converts a single raw SSE event into generic stream chunks. Throws directly when parsing fails. */
    fun accept(event: SseEvent): DecodeResult

    /** Finalizes when the SSE stream closes normally. Implementations must keep Finish idempotent across this call and explicit terminal events. */
    fun onClosed(): List<StreamChunk>
}

data class DecodeResult(
    val chunks: List<StreamChunk> = emptyList(),
    /** The provider protocol has clearly ended; the transport may close the connection proactively. */
    val completed: Boolean = false,
)
