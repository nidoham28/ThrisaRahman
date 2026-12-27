package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.domain.tool.parameters
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Guards the terminal tool's approval gate, the only one in the app. Shell commands and file
 * changes need the user's on-screen approval, reads never do, and every path that checks must
 * agree: the chat agent asks before a call runs, and a caller that cannot ask refuses it.
 */
class TerminalManagementToolTest {

    private val gated = setOf("shell_exec", "file_write", "file_edit", "file_multi_edit", "shell_job_stop")
    private val readOnly = setOf(
        "shell_list", "shell_job_list", "shell_job_get", "shell_job_wait",
        "file_read", "file_glob", "file_grep",
    )

    /** Enough arguments for every action, so decoding succeeds whichever action it carries. */
    private fun arguments(action: String): JsonObject = buildJsonObject {
        put("action", action)
        put("command", "ls -la")
        put("path", "/home/naira/notes.txt")
        put("job_id", "3d2f0a6e-1111-4222-8333-944455556666")
        put("old_string", "a")
        put("new_string", "b")
        put("content", "text")
    }

    @Test
    fun `every action is either gated or read-only`() {
        val names = TerminalAction.entries.map { it.wireName }

        assertEquals(names.size, names.toSet().size)
        assertEquals(gated + readOnly, names.toSet())
        assertEquals(gated, TerminalAction.entries.filter { it.needsUserApproval }.map { it.wireName }.toSet())
    }

    @Test
    fun `the schema requires only the action and lists every action`() {
        val definition = terminalManagementToolDefinition()
        val parameters = definition.parameters
        val required = parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content }
        val actionEnum = parameters.getValue("properties").jsonObject
            .getValue("action").jsonObject.getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }

        assertEquals(listOf("action"), required)
        assertEquals(TerminalAction.entries.map { it.wireName }.toSet(), actionEnum.toSet())
        // The wait budget is optional: a call that omitted it used to fail before anything ran.
        assertFalse("timeout_ms" in required)
        assertEquals(TERMINAL_MANAGEMENT_TOOL_NAME, definition.function.name)
    }

    @Test
    fun `the chat approval prompt and the gate without approval agree on every action`() {
        (gated + readOnly).forEach { action ->
            val args = arguments(action)
            val mustApprove = action in gated

            assertEquals(
                "gate for callers that cannot ask, for $action",
                action.takeIf { mustApprove },
                terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, args),
            )
        }
    }

    @Test
    fun `an unreadable terminal call is never allowed through unchecked`() {
        val blank = buildJsonObject { }
        val unknownAction = buildJsonObject { put("action", "rm_rf_everything") }
        val notAnObject = buildJsonObject { put("action", buildJsonObject { put("nested", true) }) }

        assertEquals("action", terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, blank))
        assertEquals("action", terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, unknownAction))
        assertEquals("action", terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, notAnObject))
    }

    @Test
    fun `other tools and readable actions pass the gate untouched`() {
        assertNull(terminalApprovalRequired("phone_control", arguments("shell_exec")))
        assertNull(terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, arguments("file_read")))
        assertNull(terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, arguments("shell_list")))
    }

    @Test
    fun `an unknown extra argument does not turn a read into a gated action`() {
        val args = buildJsonObject {
            put("action", "shell_list")
            put("cwd", "/tmp")
        }

        assertNull(terminalApprovalRequired(TERMINAL_MANAGEMENT_TOOL_NAME, args))
    }
}
