package com.naira.assistant.tool

import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.builtin.TERMINAL_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.TerminalAction
import com.naira.assistant.tool.builtin.needsUserApproval
import com.naira.assistant.tool.builtin.terminalApprovalRequired
import com.naira.assistant.tool.builtin.terminalManagementToolBlueprint
import com.naira.assistant.tool.builtin.wireName
import com.naira.assistant.tool.domain.AgentTool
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

    private fun agentTool(): AgentTool<*> =
        terminalManagementToolBlueprint().create { AssistantToolResult(JsonObject(emptyMap())) } as AgentTool<*>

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

    private fun terminalCall(args: JsonObject) =
        FunctionCall(name = TERMINAL_MANAGEMENT_TOOL_NAME, args = args)

    @Test
    fun `every action is either gated or read-only`() {
        val names = TerminalAction.entries.map { it.wireName }

        assertEquals(names.size, names.toSet().size)
        assertEquals(gated + readOnly, names.toSet())
        assertEquals(gated, TerminalAction.entries.filter { it.needsUserApproval }.map { it.wireName }.toSet())
    }

    @Test
    fun `the schema requires only the action and lists every action`() {
        val blueprint = terminalManagementToolBlueprint()
        val parameters = blueprint.parameters.jsonObject
        val required = parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content }
        val actionEnum = parameters.getValue("properties").jsonObject
            .getValue("action").jsonObject.getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }

        assertEquals(listOf("action"), required)
        assertEquals(TerminalAction.entries.map { it.wireName }.toSet(), actionEnum.toSet())
        // The wait budget is optional: a call that omitted it used to fail before anything ran.
        assertFalse("timeout_ms" in required)
        assertEquals(TERMINAL_MANAGEMENT_TOOL_NAME, blueprint.name)
    }

    @Test
    fun `the chat approval prompt and the gate without approval agree on every action`() {
        val tool = agentTool()

        (gated + readOnly).forEach { action ->
            val args = arguments(action)
            val mustApprove = action in gated

            assertEquals(
                "chat approval prompt for $action",
                mustApprove,
                tool.requiresApproval(args.toString()),
            )
            assertEquals(
                "gate for callers that cannot ask, for $action",
                action.takeIf { mustApprove },
                terminalApprovalRequired(terminalCall(args)),
            )
        }
    }

    @Test
    fun `an unreadable terminal call is never allowed through unchecked`() {
        val blank = buildJsonObject { }
        val unknownAction = buildJsonObject { put("action", "rm_rf_everything") }
        val notAnObject = buildJsonObject { put("action", buildJsonObject { put("nested", true) }) }

        assertEquals("action", terminalApprovalRequired(terminalCall(blank)))
        assertEquals("action", terminalApprovalRequired(terminalCall(unknownAction)))
        assertEquals("action", terminalApprovalRequired(terminalCall(notAnObject)))
    }

    @Test
    fun `other tools and readable actions pass the gate untouched`() {
        assertNull(terminalApprovalRequired(FunctionCall(name = "phone_control", args = arguments("shell_exec"))))
        assertNull(terminalApprovalRequired(terminalCall(arguments("file_read"))))
        assertNull(terminalApprovalRequired(terminalCall(arguments("shell_list"))))
    }

    @Test
    fun `an unknown extra argument does not turn a read into a gated action`() {
        val args = buildJsonObject {
            put("action", "shell_list")
            put("cwd", "/tmp")
        }

        assertNull(terminalApprovalRequired(terminalCall(args)))
    }
}
