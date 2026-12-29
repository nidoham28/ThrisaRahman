package com.naira.assistant.presentation.terminal.tool.result

import com.naira.assistant.presentation.terminal.tool.result.text.ShellModelText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the plain-text form the model reads for terminal results: `key: value` header lines, then
 * the raw body, with output selection and root-relative search paths.
 */
class ShellToolTextTest {

    @Test
    fun `a command result is header lines and then the raw output`() {
        val text = ShellModelText.of(
            "shell_exec",
            """{"type":"shell_exec","server":"Local Sandbox","command":"echo hi","job_id":"j1","durable":true,
               "result":{"state":"succeeded","exit_code":0,"output":"line 1\nline 2\n","truncated":false}}""",
        )!!

        assertTrue(text, text.startsWith("server: Local Sandbox\n"))
        assertTrue(text, text.contains("\njob_id: j1\n"))
        assertTrue(text, text.contains("\nstate: succeeded\n"))
        assertTrue(text, text.contains("\nexit_code: 0\n"))
        assertTrue(text, text.endsWith("line 1\nline 2\n"))
        // Call echoes, flags and the type only matter to the UI.
        assertFalse(text, text.contains("command:"))
        assertFalse(text, text.contains("durable"))
        assertFalse(text, text.contains("type:"))
        assertFalse(text, text.contains("truncated"))
    }

    @Test
    fun `tail lines keep the end of the output and say how much was dropped`() {
        val output = (1..5).joinToString("\\n", "", "\\n")
        val json = """{"type":"shell_exec","result":{"state":"succeeded","exit_code":0,"output":"$output"}}"""

        val text = ShellModelText.of("shell_exec", json, tailLines = 2)!!

        assertTrue(text, text.contains("output_tail_lines: last 2 of 5\n"))
        assertTrue(text, text.contains("output_omitted_lines: 3\n"))
        assertTrue(text, text.endsWith("... (3 lines omitted) ...\n4\n5"))
    }

    @Test
    fun `head lines keep the start of the output`() {
        val json = """{"result":{"state":"succeeded","exit_code":0,"output":"a\nb\nc\n"}}"""

        val text = ShellModelText.of("shell_exec", json, headLines = 1)!!

        assertTrue(text, text.contains("output_head_lines: first 1 of 3\n"))
        assertTrue(text, text.endsWith("a\n... (2 lines omitted) ..."))
    }

    @Test
    fun `a failed read stays one readable error line`() {
        val text = ShellModelText.of(
            "file_read",
            """{"type":"file_read","error":"error","message":"File not found: /x","server":"Local Sandbox","path":"/x"}""",
        )!!

        assertEquals("error: File not found: /x\nserver: Local Sandbox\npath: /x", text)
    }

    @Test
    fun `search results are shown relative to the search root`() {
        val glob = """{"type":"file_glob","pattern":"**/*.kt","files":["/home/naira/a.kt","/other/b.kt"],"truncated":false}"""
        assertEquals("root: /home/naira\n\na.kt\n/other/b.kt", ShellModelText.of("file_glob", glob, searchRoot = "/home/naira"))

        val grep = """{"type":"file_grep","pattern":"x","matches":[
            {"path":"/home/naira/a.kt","line":3,"content":"x here","before":["b1","b2"],"after":["a1"]}],"truncated":false}"""
        assertEquals(
            "root: /home/naira\n\na.kt-1-b1\na.kt-2-b2\na.kt:3:x here\na.kt-4-a1",
            ShellModelText.of("file_grep", grep, searchRoot = "/home/naira"),
        )
    }

    @Test
    fun `an edit result shows the numbered lines around the change`() {
        val json = """{"type":"file_edit","server":"Local Sandbox","path":"/home/naira/a.kt","replaced":1,
            "sha256":"abc","snippets":[{"start_line":10,"lines":["one","two"]}]}"""

        assertEquals(
            "edited: /home/naira/a.kt\nserver: Local Sandbox\nreplaced: 1\nsha256: abc\n\n    10\tone\n    11\ttwo",
            ShellModelText.of("file_edit", json),
        )
    }

    @Test
    fun `a result without output says so instead of an empty body`() {
        val text = ShellModelText.of("shell_exec", """{"result":{"state":"succeeded","exit_code":0,"output":""}}""")!!

        assertTrue(text, text.endsWith("(no output)"))
    }

    @Test
    fun `output selection comes from the call arguments and ignores zero or garbage`() {
        assertEquals(5, ShellModelText.tailLines("""{"tail_lines":"5"}"""))
        assertEquals(3, ShellModelText.headLines("""{"head_lines":3}"""))
        assertNull(ShellModelText.tailLines("""{"tail_lines":"0"}"""))
        assertNull(ShellModelText.tailLines("not json"))
    }

    @Test
    fun `an envelope that is not an object or a tool without a text form keeps its json`() {
        assertNull(ShellModelText.of("shell_exec", "[]"))
        val listed = """{"type":"shell_list","devices":[]}"""
        assertEquals(listed, ShellModelText.render("shell_list", "{}", listed))
    }

    @Test
    fun `a context request outside the supported range is reported before the text`() {
        val json = """{"type":"file_grep","pattern":"x","matches":[],"truncated":false}"""

        val text = ShellModelText.render("file_grep", """{"context":40}""", json)

        assertEquals("context: 10 (requested 40)\n(no matches)", text)
    }

    @Test
    fun `an overlapping head and tail selection never duplicates output lines`() {
        val json = """{"result":{"state":"succeeded","exit_code":0,"output":"a\nb\nc\n"}}"""

        val text = ShellModelText.of("shell_exec", json, headLines = 2, tailLines = 2)!!

        assertEquals("state: succeeded\nexit_code: 0\n\na\nb\nc", text)
        assertFalse(text, text.contains("lines omitted"))
    }

    @Test
    fun `a selector above the cap is clamped and reported`() {
        val json = """{"result":{"state":"succeeded","exit_code":0,"output":"line\n"}}"""

        val text = ShellModelText.render("shell_exec", """{"tail_lines":99999}""", json)

        assertTrue(text, text.startsWith("line selection capped at ${ShellLimits.OUTPUT_LINE_SELECTION_MAX} lines\n"))
    }

    @Test
    fun `an oversized model-facing result is cut with a notice instead of filling the context`() {
        val huge = "y".repeat(120_000)
        val envelope = """{"type":"shell_exec","result":{"state":"succeeded","exit_code":0,"output":"$huge"}}"""

        val text = com.naira.assistant.presentation.terminal.tool.TerminalModelText.render(
            "shell_exec", "{}", envelope,
        )

        assertTrue(text.length <= ShellLimits.MODEL_TEXT_LENGTH_LIMIT)
        assertTrue(text.contains("terminal output truncated"))
        assertTrue(text.contains("file_read"))
    }

    @Test
    fun `the text form still parses as the same result the UI reads`() {
        // The JSON envelope is unchanged by rendering; the model text is derived from it.
        val envelope = """{"type":"file_glob","pattern":"*","files":["/home/naira/a"],"truncated":true}"""
        val parsed = Json.parseToJsonElement(envelope).jsonObject as JsonObject

        assertEquals("true", parsed["truncated"].toString())
        assertTrue(ShellModelText.of("file_glob", envelope)!!.startsWith("truncated: true\n\n/home/naira/a"))
    }
}
