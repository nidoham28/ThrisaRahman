package com.naira.assistant.ai.memory

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryDuplicateDetectorTest {

    @Test
    fun `user fact and assistant acknowledgement are duplicates`() {
        assertTrue(
            MemoryDuplicateDetector.isDuplicate(
                "Remember that my favorite number is 4",
                "Got it — I've saved that your favorite number is 4. I'll keep it in mind.",
            ),
        )
    }

    @Test
    fun `user location and assistant confirmation are duplicates`() {
        assertTrue(
            MemoryDuplicateDetector.isDuplicate(
                "Remember that I'm from Bogura Bangladesh",
                "Saved — Bogura, Bangladesh noted.",
            ),
        )
    }

    @Test
    fun `different facts are not duplicates`() {
        assertFalse(
            MemoryDuplicateDetector.isDuplicate(
                "My favorite number is 4",
                "My favorite color is blue",
            ),
        )
    }

    @Test
    fun `different values for the same preference are not duplicates`() {
        assertFalse(
            MemoryDuplicateDetector.isDuplicate(
                "My favorite number is 4",
                "My favorite number is 7",
            ),
        )
    }

    @Test
    fun `filler-only text never matches`() {
        assertFalse(MemoryDuplicateDetector.isDuplicate("Got it, thanks!", "Yes, okay."))
    }
}
