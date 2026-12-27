package com.naira.assistant.presentation.terminal.tool.result

import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Pins the text edit engine behind file_edit and file_multi_edit, including line-ending choice. */
class ShellFileEditTest {

    @Test
    fun `a single replacement returns the edited content and a snippet around it`() {
        val (content, result) = ShellFileEdits.apply("a b a", "b", "B", replaceAll = false)

        assertEquals("a B a", content)
        assertEquals(1, result.replacements)
        assertNull(result.error)
        assertEquals(1, result.snippets.size)
        assertEquals(1, result.snippets.single().startLine)
        assertEquals(listOf("a B a"), result.snippets.single().lines)
    }

    @Test
    fun `a missing or ambiguous match changes nothing and explains why`() {
        val missing = ShellFileEdits.apply("abc", "zzz", "x", replaceAll = false)
        assertEquals(null, missing.first)
        assertEquals("old_string not found in file", missing.second.error)

        val ambiguous = ShellFileEdits.apply("a a", "a", "b", replaceAll = false)
        assertEquals("found 2 matches of old_string; set replace_all=true or provide a unique match", ambiguous.second.error)

        val empty = ShellFileEdits.apply("abc", "", "x", replaceAll = false)
        assertEquals("old_string is required", empty.second.error)
    }

    @Test
    fun `replace all rewrites every match`() {
        val (content, result) = ShellFileEdits.apply("a a", "a", "b", replaceAll = true)

        assertEquals("b b", content)
        assertEquals(2, result.replacements)
    }

    @Test
    fun `the file's own line ending is used for the replacement`() {
        assertEquals("X\r\n", ShellFileEdits.apply("a\r\nb\r\n", "a\nb", "X", replaceAll = false).first)
        assertEquals("x\r\ny\r\nb\r\n", ShellFileEdits.apply("a\r\nb\r\n", "a", "x\ny", replaceAll = false).first)
        assertEquals("x\ny\nb\n", ShellFileEdits.apply("a\nb\n", "a", "x\ny", replaceAll = false).first)
    }

    @Test
    fun `matches are found across CRLF and reported as ranges in the original text`() {
        assertEquals(listOf(0 until 4), ShellFileEdits.matchRanges("a\r\nb", "a\nb"))
        assertEquals(listOf(2 until 3, 6 until 7), ShellFileEdits.matchRanges("a b a b", "b"))

        // Ranges are inclusive; an empty one inserts the new text at that position.
        assertEquals("xbc", ShellFileEdits.replaceMatches("abc", listOf(0..0), "x"))
        assertEquals("xabc", ShellFileEdits.replaceMatches("abc", listOf(0 until 0), "x"))
    }

    @Test
    fun `a batch applies edits in order, each seeing the previous result`() {
        val (content, result) = ShellFileEdits.apply(
            "a c",
            listOf(ShellFileEdit("a", "ab"), ShellFileEdit("ab", "b")),
        )

        assertEquals("b c", content)
        assertEquals(2, result.replacements)
    }

    @Test
    fun `a failed batch writes nothing and names the failing edit`() {
        val (content, result) = ShellFileEdits.apply("a", listOf(ShellFileEdit("a", "b"), ShellFileEdit("zzz", "y")))

        assertNull(content)
        assertEquals("edits[1]: old_string not found in file after applying earlier edits; no changes written", result.error)
    }

    @Test
    fun `an edit near the end of a multi-line file gets numbered context lines`() {
        val text = (1..10).joinToString("\n")

        val (_, result) = ShellFileEdits.apply(text, "10", "ten", replaceAll = false)

        val snippet = result.snippets.single()
        assertEquals(7, snippet.startLine)
        assertEquals(listOf("7", "8", "9", "ten"), snippet.lines)
    }

    @Test
    fun `the sha256 precondition accepts a trimmed or upper-case hash and rejects a mismatch`() {
        val bytes = "abc".toByteArray()
        val expected = ShellFileEdits.sha256(bytes)

        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", expected)
        assertNull(ShellFileEdits.expectedSha256Error("", bytes))
        assertNull(ShellFileEdits.expectedSha256Error("  $expected  ", bytes))
        assertNull(ShellFileEdits.expectedSha256Error(expected.uppercase(), bytes))
        assertEquals(
            "file changed concurrently: expected sha256 deadbeef, got $expected",
            ShellFileEdits.expectedSha256Error("deadbeef", bytes),
        )
        assertEquals("verify expected_sha256: file does not exist", ShellFileEdits.expectedSha256Error(expected, null))
    }

    @Test
    fun `file edit snippets are bounded`() {
        // Ten separate edits produce at most ten snippets; each at most 60 lines.
        val text = (1..400).joinToString("\n", postfix = "\n")
        val edits = (1..40).map { ShellFileEdit("\n${it * 10}\n", "\n edited \n") }

        val (_, result) = ShellFileEdits.apply(text, edits)

        assertNull(result.error)
        assertEquals(40, result.replacements)
        assertTrue(result.snippets.size <= 10)
        assertTrue(result.snippetsTruncated)
        assertTrue(result.snippets.all { it.lines.size <= 60 })
    }

    @Test
    fun `an out of range match range is rejected instead of corrupting the file`() {
        try {
            ShellFileEdits.replaceMatches("abc", listOf(5 until 6), "x")
            fail("Expected an IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // The engine trusts its own match finder; anything else is a programming error.
        }
    }
}
