package com.naira.assistant.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the rules that decide which video a request refers to.
 *
 * A wrong match plays the wrong video, which is worse than a clean failure, so
 * both the accepted shapes and the rejected ones are asserted.
 */
class YouTubeLinkFormatTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun `bare id is accepted`() {
        assertEquals(id, extractYouTubeVideoId(id))
    }

    @Test
    fun `standard watch url is accepted`() {
        assertEquals(id, extractYouTubeVideoId("https://www.youtube.com/watch?v=$id"))
    }

    @Test
    fun `watch url with extra query parameters is accepted`() {
        assertEquals(
            id,
            extractYouTubeVideoId("https://www.youtube.com/watch?v=$id&t=42s&list=PL123"),
        )
    }

    @Test
    fun `share url is accepted`() {
        assertEquals(id, extractYouTubeVideoId("https://youtu.be/$id"))
        assertEquals(id, extractYouTubeVideoId("https://youtu.be/$id?t=10"))
    }

    @Test
    fun `mobile and music hosts are accepted`() {
        assertEquals(id, extractYouTubeVideoId("https://m.youtube.com/watch?v=$id"))
        assertEquals(id, extractYouTubeVideoId("https://music.youtube.com/watch?v=$id"))
    }

    @Test
    fun `shorts live and embed paths are accepted`() {
        assertEquals(id, extractYouTubeVideoId("https://www.youtube.com/shorts/$id"))
        assertEquals(id, extractYouTubeVideoId("https://www.youtube.com/live/$id"))
        assertEquals(id, extractYouTubeVideoId("https://www.youtube.com/embed/$id"))
    }

    @Test
    fun `surrounding whitespace is tolerated`() {
        assertEquals(id, extractYouTubeVideoId("  $id  "))
        assertEquals(id, extractYouTubeVideoId("  https://youtu.be/$id  "))
    }

    @Test
    fun `null blank and plain phrases are rejected`() {
        assertNull(extractYouTubeVideoId(null))
        assertNull(extractYouTubeVideoId(""))
        assertNull(extractYouTubeVideoId("   "))
        assertNull(extractYouTubeVideoId("play despacito"))
    }

    @Test
    fun `wrong length or illegal characters are rejected`() {
        assertNull(extractYouTubeVideoId("dQw4w9WgXc"))
        assertNull(extractYouTubeVideoId("dQw4w9WgXcQQ"))
        assertNull(extractYouTubeVideoId("dQw4w9WgX!Q"))
        assertNull(extractYouTubeVideoId("https://www.youtube.com/watch?v=short"))
    }

    @Test
    fun `non-video youtube links are rejected`() {
        assertNull(extractYouTubeVideoId("https://www.youtube.com/channel/UC1234567890"))
        assertNull(extractYouTubeVideoId("https://www.youtube.com/@somechannel"))
    }

    @Test
    fun `canonical watch url is built from every accepted shape`() {
        val expected = "https://www.youtube.com/watch?v=$id"
        assertEquals(expected, canonicalWatchUrl(id))
        assertEquals(expected, canonicalWatchUrl("https://youtu.be/$id"))
        assertEquals(expected, canonicalWatchUrl("https://www.youtube.com/shorts/$id"))
        assertNull(canonicalWatchUrl("some song name"))
    }

    @Test
    fun `url detection separates links from search phrases`() {
        assertTrue(looksLikeYouTubeUrl("https://www.youtube.com/watch?v=$id"))
        assertTrue(looksLikeYouTubeUrl("youtu.be/$id"))
        assertTrue(looksLikeYouTubeUrl("www.youtube.com/watch?v=$id"))
        assertFalse(looksLikeYouTubeUrl(id))
        assertFalse(looksLikeYouTubeUrl("despacito"))
        assertFalse(looksLikeYouTubeUrl(null))
    }

    @Test
    fun `durations are formatted without a fake zero`() {
        assertEquals("", formatDurationText(0))
        assertEquals("", formatDurationText(-5))
        assertEquals("0:07", formatDurationText(7))
        assertEquals("3:05", formatDurationText(185))
        assertEquals("59:59", formatDurationText(3599))
        assertEquals("1:00:00", formatDurationText(3600))
        assertEquals("2:03:04", formatDurationText(7384))
    }

    @Test
    fun `millisecond formatting always renders a clock`() {
        // The video popup and the notification show a live clock, where a blank
        // label would look broken.
        assertEquals("0:00", formatDurationMs(0))
        assertEquals("0:00", formatDurationMs(999))
        assertEquals("0:00", formatDurationMs(-1_000))
        assertEquals("0:07", formatDurationMs(7_400))
        assertEquals("3:05", formatDurationMs(185_000))
        assertEquals("1:00:00", formatDurationMs(3_600_000))
        assertEquals("2:03:04", formatDurationMs(7_384_000))
    }
}
