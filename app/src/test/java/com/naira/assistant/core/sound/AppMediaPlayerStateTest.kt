package com.naira.assistant.core.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Covers the state model that drives both control surfaces.
 *
 * The progress fraction feeds a progress bar and the notification's progress
 * (`max = 1000`), so it must stay inside 0..1 and must not divide by zero when a
 * stream reports an unknown duration.
 */
class AppMediaPlayerStateTest {

    private fun state(positionMs: Long, durationMs: Long) = AppMediaPlayer.PlaybackState(
        isActive = true,
        isPlaying = true,
        positionMs = positionMs,
        durationMs = durationMs,
    )

    @Test
    fun `default state is inactive and not playing`() {
        val idle = AppMediaPlayer.PlaybackState()
        assertFalse(idle.isActive)
        assertFalse(idle.isPlaying)
        assertEquals(0f, idle.progress, 0f)
    }

    @Test
    fun `progress reflects the position`() {
        assertEquals(0f, state(positionMs = 0, durationMs = 100_000).progress, 0.0001f)
        assertEquals(0.5f, state(positionMs = 50_000, durationMs = 100_000).progress, 0.0001f)
        assertEquals(1f, state(positionMs = 100_000, durationMs = 100_000).progress, 0.0001f)
    }

    @Test
    fun `unknown duration reports zero progress instead of dividing by zero`() {
        assertEquals(0f, state(positionMs = 5_000, durationMs = 0).progress, 0f)
        assertEquals(0f, state(positionMs = 5_000, durationMs = -1).progress, 0f)
    }

    @Test
    fun `progress is clamped when the position overshoots the duration`() {
        // Live streams and post-roll ads can report a position past the duration.
        assertEquals(1f, state(positionMs = 200_000, durationMs = 100_000).progress, 0.0001f)
        assertEquals(0f, state(positionMs = -5_000, durationMs = 100_000).progress, 0f)
    }

    @Test
    fun `skip step is ten seconds in both directions`() {
        assertEquals(10_000L, AppMediaPlayer.SKIP_STEP_MS)
    }

    @Test
    fun `video request carries everything the popup needs`() {
        // The popup cannot query the extractor, so the request must be complete:
        // a missing title or stream URL would render an unusable panel.
        val request = VideoPlaybackController.Request(
            title = "A video",
            channel = "A channel",
            videoId = "dQw4w9WgXcQ",
            streamUrl = "https://example.invalid/stream.mp4",
            watchUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            durationMs = 210_000L,
        )

        VideoPlaybackController.show(request)
        assertEquals(request, VideoPlaybackController.request.value)

        VideoPlaybackController.clear()
        assertEquals(null, VideoPlaybackController.request.value)
    }
}
