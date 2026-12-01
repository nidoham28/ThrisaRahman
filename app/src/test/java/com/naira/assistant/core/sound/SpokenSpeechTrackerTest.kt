package com.naira.assistant.core.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenSpeechTrackerTest {

    @Test
    fun `speaks one sentence at a time while the reply streams`() {
        val tracker = SpokenSpeechTracker()
        val partial = "The weather is clear today. Tomorrow looks "

        assertFalse(tracker.hasNew(partial, done = false))
        val first = tracker.next(partial, done = false)
        assertEquals("The weather is clear today. ", partial.substring(first!!.from, first.to))
        assertNull(tracker.next(partial, done = false))
        assertFalse(tracker.hasNew(partial, done = false))
    }

    @Test
    fun `completes the remaining text when the reply finishes`() {
        val tracker = SpokenSpeechTracker()
        val partial = "The weather is clear today. Tomorrow "
        tracker.next(partial, done = false)

        val finalText = "The weather is clear today. Tomorrow looks wet."
        assertTrue(tracker.hasNew(finalText, done = true))
        val rest = tracker.next(finalText, done = true)!!
        assertEquals("Tomorrow looks wet.", finalText.substring(rest.from, rest.to))
        assertNull(tracker.next(finalText, done = true))
    }

    @Test
    fun `peek reports the next sentence without consuming it`() {
        val tracker = SpokenSpeechTracker()
        val text = "First sentence here. Second sentence here. "

        val peeked = tracker.peek(text, done = false)!!
        val taken = tracker.next(text, done = false)!!

        assertEquals(peeked, taken)
        assertNull(tracker.peek(text, done = false))
    }

    @Test
    fun `a replaced reply is not replayed`() {
        val tracker = SpokenSpeechTracker()
        val original = "Here is the answer you asked for. "
        tracker.next(original, done = false)

        // Same conversation turn, but the bubble content changed completely.
        val replacement = "Something else entirely now. "
        assertTrue(tracker.hasNew(replacement, done = false))
        val span = tracker.next(replacement, done = false)!!
        assertEquals(0, span.from)
        assertEquals(replacement.length, span.to)
    }

    @Test
    fun `a short replacement is silently ignored instead of replaying`() {
        val tracker = SpokenSpeechTracker()
        tracker.next("A fairly long first answer that was already heard. ", done = false)

        val shorter = "OK"
        assertFalse(tracker.hasNew(shorter, done = true))
        assertNull(tracker.next(shorter, done = true))
    }

    @Test
    fun `sentences shorter than the minimum chunk are not split early`() {
        val tracker = SpokenSpeechTracker()
        val text = "Hi. There is more coming after this sentence. "

        val first = tracker.next(text, done = false)!!
        assertEquals(
            "Hi. There is more coming after this sentence. ",
            text.substring(first.from, first.to),
        )
    }

    @Test
    fun `newline ends a sentence`() {
        val tracker = SpokenSpeechTracker()
        val text = "First line of the reply\nSecond line follows here\n"

        val first = tracker.next(text, done = false)!!
        assertEquals("First line of the reply\n", text.substring(first.from, first.to))
    }

    @Test
    fun `bengali sentence terminator is honoured`() {
        val tracker = SpokenSpeechTracker()
        val text = "আজ আবহাওয়া পরিষ্কার আছে। আগামীকাল বৃষ্টি হতে পারে। "

        val first = tracker.next(text, done = false)!!
        assertEquals("আজ আবহাওয়া পরিষ্কার আছে। ", text.substring(first.from, first.to))
    }
}
