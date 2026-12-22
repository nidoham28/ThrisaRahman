package com.nidoham.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalCommandInterfaceTest {

    @Test
    fun `success output is cleaned into plain readable text`() {
        val result = TerminalCommandResult(
            command = "echo hi",
            exitCode = 0,
            output = "\u001B[32mhello\u001B[0m\r\n10%\r100%\n",
        )

        assertEquals("hello\n100%", result.toPlainText())
        assertTrue(result.success)
    }

    @Test
    fun `failure appends the exit code`() {
        val result = TerminalCommandResult("false", 1, "something broke\n")

        assertEquals("something broke\n(exit code 1)", result.toPlainText())
        assertFalse(result.success)
    }

    @Test
    fun `error text is returned without extra formatting`() {
        val result = TerminalCommandResult("su", -1, error = "This command is blocked.")

        assertEquals("This command is blocked.", result.toPlainText())
        assertFalse(result.success)
    }

    @Test
    fun `empty output reports completion clearly`() {
        assertEquals(
            "Command finished without output.",
            TerminalCommandResult("true", 0, "").toPlainText(),
        )
        assertEquals(
            "Command failed with exit code 2.",
            TerminalCommandResult("false", 2, "").toPlainText(),
        )
    }

    @Test
    fun `long output keeps the tail within the limit`() {
        val output = "a".repeat(100) + "tail"
        val text = TerminalCommandResult("cat file", 0, output).toPlainText(limit = 8)

        assertTrue(text.startsWith("… (earlier output trimmed)"))
        assertTrue(text.endsWith("tail"))
        assertTrue(text.length < output.length)
    }
}
