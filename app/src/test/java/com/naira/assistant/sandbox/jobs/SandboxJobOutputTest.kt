package com.naira.assistant.sandbox.jobs

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the bounded output tail a durable shell job keeps while it runs. */
class SandboxJobOutputTest {

    private val capacity = ShellLimits.COMMAND_OUTPUT_MAX_BYTES

    @Test
    fun `output is kept whole until it outgrows the tail`() {
        val output = SandboxJobOutput()

        output.append("hello ")
        output.append("world")

        assertEquals("hello world", output.text())
        assertEquals(11L, output.totalBytes)
        assertFalse(output.truncated)
    }

    @Test
    fun `output beyond the tail drops the oldest bytes and keeps every character intact`() {
        val output = SandboxJobOutput()
        output.append("x".repeat(capacity - 1))

        // Two bytes for one character: exactly one byte too many for the tail.
        output.append("é")

        assertEquals(capacity + 1L, output.totalBytes)
        assertTrue(output.truncated)
        val text = output.text()
        assertEquals(capacity, text.toByteArray(Charsets.UTF_8).size)
        assertTrue(text.endsWith("é"))
        assertTrue(text.startsWith("x"))
    }

    @Test
    fun `a single chunk larger than the tail keeps only its end`() {
        val output = SandboxJobOutput()

        output.append("a" + "b".repeat(capacity + 10))

        assertEquals("b".repeat(capacity), output.text())
        assertEquals(capacity + 11L, output.totalBytes)
        assertTrue(output.truncated)
    }

    @Test
    fun `restored output keeps the byte count of what was discarded`() {
        val output = SandboxJobOutput(initial = "kept", total = 5000)

        assertEquals("kept", output.text())
        assertEquals(5000L, output.totalBytes)
        assertTrue(output.truncated)
    }

    @Test
    fun `a chunk that would split a character across the tail edge never yields broken text`() {
        val output = SandboxJobOutput()
        output.append("x".repeat(capacity - 2))

        // Fills the tail exactly with a multi-byte character at the end.
        output.append("é")

        assertFalse(output.truncated)
        assertEquals("x".repeat(capacity - 2) + "é", output.text())
    }
}
