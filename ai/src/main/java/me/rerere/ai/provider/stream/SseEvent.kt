package me.rerere.ai.provider.stream

import kotlinx.serialization.Serializable

/**
 * Server-Sent Event independent of any specific HTTP client.
 *
 * [event] corresponds to SSE's `event` field; the `type` in the provider response JSON stays inside [data].
 * Trace tests record at this layer, so it can be reused across OkHttp, Ktor, or other transport implementations.
 */
@Serializable
data class SseEvent(
    val id: String? = null,
    val event: String? = null,
    val data: String,
    val retryMillis: Long? = null,
)
