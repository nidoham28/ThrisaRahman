package com.naira.assistant.presentation.terminal.tool.result

import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines
import com.naira.assistant.presentation.terminal.tool.result.read.FileReadArgs
import com.naira.assistant.presentation.terminal.tool.result.read.FileReadLine
import com.naira.assistant.presentation.terminal.tool.result.read.FileReadLineCollector
import com.naira.assistant.presentation.terminal.tool.result.read.FileReadLines
import com.naira.assistant.presentation.terminal.tool.result.read.ShellFileReadArgs
import com.naira.assistant.presentation.terminal.tool.result.read.ShellFileReadJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins file_read's paging contract: how arguments are read, how a slice is trimmed to the
 * result budget with a safe continuation offset, and how errors are normalized.
 */
class BoundedFileReadJsonTest {

    private fun args(vararg pairs: Pair<String, Any?>): Map<String, JsonElement> =
        pairs.associate { (key, value) ->
            key to when (value) {
                is Number -> JsonPrimitive(value)
                else -> JsonPrimitive(value.toString())
            }
        }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun string(obj: JsonObject, key: String): String =
        (obj[key] as? JsonPrimitive)?.content ?: error("'$key' is missing from $obj")

    private fun result(content: String, offset: Long = 0, truncated: Boolean = false, bytesRead: Long = -1) =
        ShellFileReadResult(
            content = content, lines = ShellTextLines.count(content), totalLines = 1, totalBytes = 100,
            returnedBytes = content.toByteArray(Charsets.UTF_8).size.toLong(), offset = offset, limit = 1_048_576,
            truncated = truncated, bytesRead = bytesRead,
        )

    private val server = "Local Sandbox"

    @Test
    fun `unset paging arguments mean byte mode from the start`() {
        val (parsed, error) = ShellFileReadArgs.parse(emptyMap())

        assertNull(error)
        assertEquals(FileReadArgs(0, 0, lineMode = false, startLine = 1, maxLines = 200), parsed)
    }

    @Test
    fun `zero is the same as unset but a real start line switches to line mode`() {
        val zeros = ShellFileReadArgs.parse(args("offset" to 10, "limit" to 0, "start_line" to "0", "max_lines" to "0"))

        assertNull(zeros.second)
        assertEquals(FileReadArgs(10, 0, lineMode = false, startLine = 1, maxLines = 200), zeros.first)

        val lines = ShellFileReadArgs.parse(args("start_line" to 7, "max_lines" to 5))
        assertEquals(FileReadArgs(0, 0, lineMode = true, startLine = 7, maxLines = 5), lines.first)
    }

    @Test
    fun `invalid paging arguments name the offending field`() {
        fun errorFor(vararg pairs: Pair<String, Any?>) = ShellFileReadArgs.parse(args(*pairs)).second

        assertEquals("start_line must be an integer", errorFor("start_line" to "seven"))
        assertEquals("start_line must be at least 1", errorFor("start_line" to -1))
        assertEquals("max_lines must be an integer", errorFor("max_lines" to "many"))
        assertEquals("max_lines must be at least 1", errorFor("max_lines" to -2))
    }

    @Test
    fun `a slice that fits reports the backend's consumed bytes as the next offset`() {
        val envelope = json(
            ShellFileReadJson.content(server, "/home/naira/a", result("abc", offset = 20, truncated = true, bytesRead = 10)),
        )

        assertEquals("file_read", string(envelope, "type"))
        assertEquals("abc", string(envelope, "content"))
        assertEquals("1", string(envelope, "lines"))
        assertEquals("20", string(envelope, "offset"))
        assertEquals("true", string(envelope, "truncated"))
        assertEquals("30", string(envelope, "next_offset"))
    }

    @Test
    fun `a slice that is too large is trimmed to the result budget`() {
        val content = "a".repeat(120_000)
        val slice = result(content, offset = 5, truncated = true)

        val untrimmed = ShellFileReadJson.content(server, "/home/naira/a", slice, maxLength = 1_000_000)
        assertTrue("The sample must be large enough to exercise trimming.", untrimmed.length > 100_000)

        val trimmed = json(ShellFileReadJson.content(server, "/home/naira/a", slice, maxLength = 5_000))
        val kept = string(trimmed, "content")
        assertEquals("true", string(trimmed, "truncated"))
        assertTrue(kept.isNotEmpty())
        assertTrue("trimmed: ${kept.length}", kept.length < 5_000)
        // ASCII text, so the byte count equals the character count.
        assertEquals(5 + kept.length.toLong(), string(trimmed, "next_offset").toLong())
    }

    @Test
    fun `a slice that does not report consumed bytes continues after the content`() {
        val envelope = json(ShellFileReadJson.content(server, "/p", result("héllo", offset = 1, truncated = true)))

        // héllo is 6 UTF-8 bytes.
        assertEquals(7, string(envelope, "next_offset").toLong())
    }

    @Test
    fun `line mode joins a line that is split across slices and strips a trailing CR`() = runBlocking {
        // The file is "l1\r\nl2\nl3x\nl4\n" (17 bytes); the third line is cut between the two slices.
        val slices = ArrayDeque(listOf("l1\r\nl2\nl3", "x\nl4\n"))
        val lines = FileReadLineCollector.collect(
            offset = 0, startLine = 2, maxLines = 10,
            read = { _, _ ->
                val slice = slices.removeFirst()
                result(slice, truncated = slices.isNotEmpty())
            },
            onError = { error("unexpected read error: $it") },
        )!!

        assertEquals(listOf("l2", "l3x", "l4"), lines.lines.map { it.text })
        assertEquals(listOf(2, 3, 4), lines.lines.map { it.number })
        // Byte offsets just past each line's terminator, for continuing the read.
        assertEquals(listOf(7L, 11L, 14L), lines.lines.map { it.endOffset })
        assertFalse(lines.hasMore)
    }

    @Test
    fun `line mode stops at the requested number of lines and reports more`() = runBlocking {
        val lines = FileReadLineCollector.collect(
            offset = 0, startLine = 1, maxLines = 1,
            read = { _, _ -> result("first\nsecond\n", truncated = false) },
            onError = { error("unexpected read error: $it") },
        )!!

        assertEquals(listOf("first"), lines.lines.map { it.text })
        assertTrue(lines.hasMore)
    }

    @Test
    fun `line mode output numbers lines and points at the next page`() {
        val lines = FileReadLines(
            lines = listOf(FileReadLine(4, "four", 40), FileReadLine(5, "five", 45)),
            hasMore = true, totalLines = 9, totalBytes = 90, sha256 = "abc",
        )

        val envelope = json(ShellFileReadJson.encodeLines(server, "/p", 0, 4, lines))

        assertEquals("     4\tfour\n     5\tfive", string(envelope, "content"))
        assertEquals("4", string(envelope, "start_line"))
        assertEquals("5", string(envelope, "end_line"))
        assertEquals("2", string(envelope, "lines"))
        assertEquals("true", string(envelope, "has_more"))
        assertEquals("6", string(envelope, "next_start_line"))
        assertEquals("45", string(envelope, "next_offset"))
        assertEquals("abc", string(envelope, "sha256"))
    }

    @Test
    fun `a start line past the end of the file is reported instead of failing`() {
        val lines = FileReadLines(emptyList(), hasMore = true, totalLines = 3, totalBytes = 30, notReached = true)

        val envelope = json(ShellFileReadJson.encodeLines(server, "/p", 0, 9, lines))

        assertEquals("start_line 9 is past the end of the file", string(envelope, "message"))
        assertEquals("8", string(envelope, "end_line"))
    }

    @Test
    fun `missing-file diagnostics are normalized and keep the original as detail`() {
        val missing = json(ShellFileReadJson.error(server, "/a", "open /a: no such file or directory"))
        assertEquals("File not found: /a", string(missing, "message"))
        assertEquals("open /a: no such file or directory", string(missing, "detail"))

        val exact = json(ShellFileReadJson.error(server, "/a", "File not found: /a"))
        assertEquals("File not found: /a", string(exact, "message"))
        assertNull(exact["detail"])

        val other = json(ShellFileReadJson.error(server, "/a", "permission denied"))
        assertEquals("permission denied", string(other, "message"))
        assertEquals("/a", string(other, "path"))
    }

    @Test
    fun `line mode returns the read error when the backend fails`() = runBlocking {
        val envelope = json(
            ShellFileReadJson.lines(
                server, "/a", 0, 1, 10,
                read = { _, _ -> result("").copy(error = "File not found: /a") },
            ),
        )

        assertEquals("error", string(envelope, "error"))
        assertEquals("File not found: /a", string(envelope, "message"))
    }

    @Test
    fun `a long result is reduced by whole lines to fit the budget`() {
        val lines = FileReadLines(
            lines = (1..400).map { FileReadLine(it, "x".repeat(300), it * 100L) },
            hasMore = true, totalLines = 400, totalBytes = 1000,
        )

        val envelope = json(ShellFileReadJson.encodeLines(server, "/p", 0, 1, lines, maxLength = 10_000))
        val kept = string(envelope, "content").split('\n')

        assertTrue("kept ${kept.size} lines", kept.size in 1 until 400)
        assertEquals("true", string(envelope, "truncated"))
        assertEquals(kept.size.toLong() + 1, string(envelope, "next_start_line").toLong())
        assertEquals("x".repeat(300), kept.last().substringAfter('\t'))
    }
}
