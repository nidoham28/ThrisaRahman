package com.naira.assistant.core.database.chat

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Covers the one-line label used for Recent titles and previews.
 *
 * A long or multi-line bubble must not produce a list row with a stray newline
 * or unbounded text, so both collapsing and truncation are asserted.
 */
class ChatLabelTest {

    @Test
    fun `single line text is preserved`() {
        assertEquals("Plan my day", "Plan my day".toSingleLineLabel())
    }

    @Test
    fun `newlines and repeated spaces collapse to single spaces`() {
        assertEquals("First Second part", "First\n\nSecond   part".toSingleLineLabel())
    }

    @Test
    fun `surrounding whitespace is trimmed`() {
        assertEquals("Hello", "   Hello \n ".toSingleLineLabel())
    }

    @Test
    fun `long text is truncated with an ellipsis`() {
        val label = "a".repeat(120).toSingleLineLabel(maxLength = 10)
        assertEquals(11, label.length)
        assertEquals("aaaaaaaaaa…", label)
    }

    @Test
    fun `text at the limit is not truncated`() {
        val exact = "a".repeat(10)
        assertEquals(exact, exact.toSingleLineLabel(maxLength = 10))
    }

    @Test
    fun `blank text stays blank`() {
        assertEquals("", "   ".toSingleLineLabel())
    }
}
