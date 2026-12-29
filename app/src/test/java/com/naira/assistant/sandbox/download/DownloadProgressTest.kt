package com.naira.assistant.sandbox.download

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pins the percentage rounding and unknown-total rule of [DownloadProgress]. */
class DownloadProgressTest {

    @Test
    fun `fraction rounds to a whole percent clamped to 0 through 100`() {
        assertEquals(0, DownloadProgress(0f).percent)
        assertEquals(42, DownloadProgress(0.424f).percent)
        assertEquals(100, DownloadProgress(1f).percent)
        assertEquals(100, DownloadProgress(1.2f).percent)
        assertEquals(0, DownloadProgress(-0.2f).percent)
    }

    @Test
    fun `an unknown fraction has no percent`() {
        assertNull(DownloadProgress(null, 120L, null).percent)
    }

    @Test
    fun `a reported fraction keeps the byte counts for the progress label`() {
        val progress = DownloadProgress(0.25f, downloadedBytes = 1024L, totalBytes = 4096L)

        assertEquals(25, progress.percent)
        assertEquals(1024L, progress.downloadedBytes)
        assertEquals(4096L, progress.totalBytes)
        assertEquals(0.25f, progress.fraction!!, abs(0.0001f))
    }
}
