package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the terminal tools' approval gate, the only one in the app. Shell commands and file
 * changes need the user's on-screen approval, reads never do, and every path that checks must
 * agree: the chat agent asks before a call runs, and a caller that cannot ask refuses it.
 */
class TerminalManagementToolTest {

    private val gated = setOf("shell_exec", "file_write", "file_edit", "file_multi_edit", "shell_job_stop")
    private val readOnly = setOf(
        "shell_list", "shell_job_list", "shell_job_get", "shell_job_wait",
        "file_read", "file_glob", "file_grep",
    )

    /** Enough arguments for every tool, so decoding succeeds whichever terminal tool is called. */
    private fun arguments(): JsonObject = buildJsonObject {
        put("command", "ls -la")
        put("path", "/home/naira/notes.txt")
        put("job_id", "3d2f0a6e-1111-4222-8333-944455556666")
        put("old_string", "a")
        put("new_string", "b")
        put("content", "text")
    }

    @Test
    fun `every terminal tool is either gated or read-only`() {
        val names = TerminalAction.entries.map { it.wireName }

        assertEquals(names.size, names.toSet().size)
        assertEquals(gated + readOnly, names.toSet())
        assertEquals(gated, TerminalAction.entries.filter { it.needsUserApproval }.map { it.wireName }.toSet())
    }

    @Test
    fun `every terminal tool is registered independently without an action enum`() {
        TerminalAction.entries.forEach { action ->
            val name = action.wireName
            val definition = ToolRegistry.find(name)
                ?: error("$name must be registered as an independent tool.")
            val parameters = definition.parameters
            val properties = parameters.getValue("properties").jsonObject
            val required = (parameters["required"] as? kotlinx.serialization.json.JsonArray)
                .orEmpty().map { it.jsonPrimitive.content }

            assertEquals(name, definition.function.name)
            assertTrue("$name must declare properties.", "type" in parameters)
            assertTrue("$name must not expose an action enum.", "action" !in properties)
            assertTrue("$name must require explicit arguments.", "command" !in required || name == "shell_exec")
            assertTrue("$name must have a meaningful description.", definition.function.description.length > 20)
        }
        assertNull("terminal_management must not exist as a grouped tool.", ToolRegistry.find("terminal_management"))
    }

    @Test
    fun `the chat approval prompt and the gate without approval agree on every tool`() {
        (gated + readOnly).forEach { name ->
            val mustApprove = name in gated

            assertEquals(
                "gate for callers that cannot ask, for $name",
                name.takeIf { mustApprove },
                terminalApprovalRequired(name, arguments()),
            )
        }
    }

    @Test
    fun `unreadable arguments cannot turn a gated terminal tool read-only`() {
        val blank = buildJsonObject { }
        val odd = buildJsonObject { put("path", buildJsonObject { put("nested", true) }) }

        assertEquals("shell_exec", terminalApprovalRequired("shell_exec", blank))
        assertEquals("shell_exec", terminalApprovalRequired("shell_exec", odd))
        assertEquals("file_write", terminalApprovalRequired("file_write", odd))
    }

    @Test
    fun `non-terminal tools and readable tools pass the gate untouched`() {
        assertNull(terminalApprovalRequired("open_app", arguments()))
        assertNull(terminalApprovalRequired("file_read", arguments()))
        assertNull(terminalApprovalRequired("shell_list", arguments()))
    }

    @Test
    fun `an unknown terminal tool name is not silently approved`() {
        assertNull(terminalApprovalRequired("terminal_management", arguments()))
        assertNull(inputAt("rm_rf_everything"))
    }

    private fun inputAt(name: String): String? = terminalApprovalRequired(name, arguments())

    @Test
    fun `the shell command tool requires the command argument`() {
        val shellExec = ToolRegistry.find("shell_exec") ?: error("shell_exec must be registered.")
        val required = shellExec.parameters.getValue("required").jsonArray
            .map { it.jsonPrimitive.content }
        assertEquals(listOf("command"), required)
        assertNotNull(shellExec.parameters.getValue("properties").jsonObject["workdir"])
    }
}
