package com.naira.assistant.sandbox.packages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins parsing of apt-get's `Progress: [ xx%]` status lines. */
class AptProgressTest {

    @Test
    fun `apt progress lines yield their whole percent`() {
        assertEquals(0, AptProgress.percent("Progress: [  0%] [Working]"))
        assertEquals(42, AptProgress.percent("Progress: [ 42%] [142 kB]"))
        assertEquals(100, AptProgress.percent("Progress: [100%] [1,234 kB]"))
        assertEquals(7, AptProgress.percent("Progress: [  7%]"))
    }

    @Test
    fun `ordinary apt output has no percent`() {
        assertNull(AptProgress.percent("Get:1 http://deb.debian.org/debian trixie/main arm64 python3 arm64"))
        assertNull(AptProgress.percent("Reading package lists..."))
        assertNull(AptProgress.percent("Progress: [not a number]"))
    }

    @Test
    fun `only lines that are apt progress updates are recognized`() {
        assertTrue(AptProgress.isProgressLine("Progress: [ 42%] [142 kB]"))
        assertFalse(AptProgress.isProgressLine("Progress: something else"))
        assertFalse(AptProgress.isProgressLine("Get:1 https://example.org Progress: [ 10%]"))
    }
}
