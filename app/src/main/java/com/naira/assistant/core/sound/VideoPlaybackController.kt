package com.naira.assistant.core.sound

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hand-off point between the `play_stream_video` multimedia action and the video popup.
 *
 * The tool runs deep inside the agent loop and cannot open UI itself, and the UI
 * cannot be reached from a background coroutine. This object is the seam: the
 * tool publishes a [Request], the chat screen observes it and shows
 * [com.naira.assistant.presentation.main.component.VideoPlayerDialog], and the
 * UI calls [clear] when the popup closes.
 *
 * A `StateFlow` (rather than a channel) means the popup survives a
 * configuration change: recomposition still sees the pending request instead of
 * losing it in a consumed event.
 */
object VideoPlaybackController {

    /**
     * A video the user asked to watch.
     *
     * [streamUrl] is the progressive (audio+video) stream URL resolved by
     * NewPipeExtractor — the popup streams it directly, which is why video and
     * audio playback are separate paths.
     */
    data class Request(
        val title: String,
        val channel: String?,
        val videoId: String?,
        val streamUrl: String,
        /** Canonical watch URL, kept so the popup can offer "open in browser". */
        val watchUrl: String?,
        val durationMs: Long,
    )

    private val _request = MutableStateFlow<Request?>(null)

    /** The pending video request, or null when no popup should be shown. */
    val request: StateFlow<Request?> = _request.asStateFlow()

    /** Publishes a request, replacing any earlier one. */
    fun show(request: Request) {
        _request.value = request
    }

    /** Clears the request so the popup closes and does not reopen. */
    fun clear() {
        _request.value = null
    }
}
