package com.naira.assistant.presentation.terminal.tool.result

import com.naira.assistant.sandbox.files.PortableGlobMatcher
import com.naira.assistant.sandbox.files.SandboxVirtualPaths
import com.naira.assistant.sandbox.packages.SandboxOutputLines
import com.naira.assistant.presentation.terminal.tool.result.output.ShellOutputReader.readBoundedShellOutput
import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines
import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines.shellGrepLine
import com.naira.assistant.presentation.terminal.tool.result.output.ShellUtf8
import com.naira.assistant.presentation.terminal.tool.result.output.ShellUtf8.shellUtf8Prefix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the small text, encoding and path helpers shared by the terminal's file tools. */
class ShellTextUtilitiesTest {

    @Test
    fun `a file slice never starts or ends inside a multi-byte character`() {
        val hello = "héllo".toByteArray(Charsets.UTF_8) // 68 c3 a9 6c 6c 6f

        // A slice that starts inside é drops its orphaned continuation byte.
        val (cutLead, consumedLead) = ShellUtf8.decodeFileSlice(hello.copyOfRange(2, 6), length = 4, reachesEndOfFile = false)
        assertEquals("llo", cutLead)
        assertEquals(4, consumedLead)

        // A trailing rune prefix is dropped unless the slice reaches the end of the file.
        val (cutTail, consumedTail) = ShellUtf8.decodeFileSlice(hello, length = 2, reachesEndOfFile = false)
        assertEquals("h", cutTail)
        assertEquals(1, consumedTail)

        // At the end of the file nothing is trimmed, so the partial byte decodes as U+FFFD.
        val (atEnd, consumedEnd) = ShellUtf8.decodeFileSlice(hello, length = 2, reachesEndOfFile = true)
        assertEquals("h\uFFFD", atEnd)
        assertEquals(2, consumedEnd)
    }

    @Test
    fun `grep line numbers ignore a trailing newline and strip CR`() {
        val matches = mutableListOf<ShellGrepMatch>()

        ShellTextLines.grep("/a", "x\r\nmatch here\r\nz\n", Regex("match"), context = 1, limit = 10, matches)

        val match = matches.single()
        assertEquals(2, match.line)
        assertEquals("match here", match.content)
        assertEquals(listOf("x"), match.before)
        assertEquals(listOf("z"), match.after)
    }

    @Test
    fun `grep stops at its limit and caps long lines without splitting a surrogate pair`() {
        val matches = mutableListOf<ShellGrepMatch>()
        val longLine = "a".repeat(501)

        ShellTextLines.grep("/a", "$longLine\nhit\n", Regex("hit|a+"), context = 0, limit = 1, matches)

        assertEquals(500, matches.single().content.length)
        // A cut that would split a surrogate pair stops before it.
        assertEquals("a".repeat(499), ("a".repeat(499) + "\uD83D\uDE00").shellGrepLine())
        assertEquals("short", "short".shellGrepLine())
    }

    @Test
    fun `line counting treats a final unterminated line as a line and no phantom after a newline`() {
        assertEquals(0, ShellTextLines.count(""))
        assertEquals(1, ShellTextLines.count("a"))
        assertEquals(1, ShellTextLines.count("a\n"))
        assertEquals(2, ShellTextLines.count("a\nb"))
    }

    @Test
    fun `a UTF-8 prefix never cuts a character`() {
        assertEquals("aé", "aébc".shellUtf8Prefix(3))
        assertEquals("a", "aébc".shellUtf8Prefix(2))
        assertEquals("", "aébc".shellUtf8Prefix(0))
    }

    @Test
    fun `bounded output keeps the start and reports truncation on a character boundary`() {
        val text = "héllo wörld".toByteArray(Charsets.UTF_8)

        val (whole, truncatedWhole) = text.inputStream().readBoundedShellOutput(maxBytes = 100)
        assertEquals("héllo wörld" to false, whole to truncatedWhole)

        // héllo is 6 bytes; 5 bytes keep "héll" whole and drop the final l.
        val (fiveBytes, truncatedFive) = text.inputStream().readBoundedShellOutput(maxBytes = 5)
        assertEquals("héll" to true, fiveBytes to truncatedFive)

        val (split, truncatedSplit) = text.inputStream().readBoundedShellOutput(maxBytes = 2)
        assertEquals("h" to true, split to truncatedSplit)
    }

    @Test
    fun `a relative glob matches a basename at any depth and a rooted one only below the base`() {
        val files = listOf("/h/a.kt", "/h/d/b.kt", "/h/c.txt")

        assertEquals(listOf("/h/a.kt", "/h/d/b.kt"), SandboxVirtualPaths.globMatch(files, "*.kt", "/h"))
        assertEquals(listOf("/h/d/b.kt"), SandboxVirtualPaths.globMatch(files, "d/*.kt", "/h"))
        assertEquals(listOf("/h/d/b.kt"), SandboxVirtualPaths.globMatch(files, "/h/d/*.kt"))
        assertEquals(files, SandboxVirtualPaths.globMatch(files, "", "/h"))
    }

    @Test
    fun `virtual paths are absolute with separators collapsed`() {
        assertEquals("/a/b", SandboxVirtualPaths.normalize(" a//b/ "))
        assertEquals("/", SandboxVirtualPaths.normalize(""))
        assertEquals("/x", SandboxVirtualPaths.normalize("\\x"))
    }

    @Test
    fun `the glob matcher handles stars, double stars, questions and classes`() {
        assertTrue(PortableGlobMatcher.matches("/h/**/*.kt", "/h/d/e/b.kt"))
        assertTrue(PortableGlobMatcher.matches("/h/**/*.kt", "/h/b.kt"))
        assertFalse(PortableGlobMatcher.matches("/h/*.kt", "/h/d/b.kt"))
        assertTrue(PortableGlobMatcher.matches("/h/?.kt", "/h/a.kt"))
        assertTrue(PortableGlobMatcher.matches("/h/[ab].kt", "/h/b.kt"))
        assertFalse(PortableGlobMatcher.matches("/h/[!ab].kt", "/h/b.kt"))
        assertFalse(PortableGlobMatcher.matches("/h/*.kt", "/h/c.txt"))
    }

    @Test
    fun `package-manager output is reassembled into whole lines`() {
        val emitted = mutableListOf<String>()
        val lines = SandboxOutputLines { emitted += it }

        lines.accept("Downloading a")
        lines.accept("b\r\nc")
        lines.accept("\rd")
        lines.flush()

        assertEquals(listOf("Downloading ab", "c", "d"), emitted)
    }

    @Test
    fun `a line that never ends is still cut at a bounded length`() {
        val emitted = mutableListOf<String>()
        val lines = SandboxOutputLines { emitted += it }

        lines.accept("x".repeat(4096) + "y")

        assertEquals(listOf("x".repeat(4096)), emitted)
        lines.flush()
        assertEquals(listOf("x".repeat(4096), "y"), emitted)
    }
}
