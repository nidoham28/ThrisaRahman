package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolParameterType
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.SkillTools
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.builtin.DeviceAction
import com.naira.assistant.tool.builtin.DeviceManagementArgs
import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS
import com.naira.assistant.tool.builtin.TermuxCommandAction
import com.naira.assistant.tool.builtin.TermuxCommandArgs
import com.naira.assistant.tool.domain.AgentTool
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoogToolRegistryTest {

    @Test
    fun `all class based tool blueprints register with Koog and keep required parameters`() {
        val blueprints: List<ToolBlueprint> =
            ToolRegistry.definitions + SkillTools.blueprints(ToolRegistry.definitions.map { it.name }.toSet())
        val registry = createKoogToolRegistry(blueprints, executeTool = {
            AssistantToolResult(JsonObject(emptyMap()))
        })

        assertEquals(blueprints.map { it.name }, registry.tools.map { it.name })
        blueprints.forEach { blueprint ->
            val descriptor = registry.getTool(blueprint.name).descriptor
            assertEquals(blueprint.name, descriptor.name)
            assertEquals(
                blueprint.descriptor.requiredParameters.map { it.name }.toSet(),
                descriptor.requiredParameters.map { it.name }.toSet(),
            )
        }
    }

    @Test
    fun `Koog descriptor preserves grouped action enum and property descriptions`() {
        val blueprints = ToolRegistry.definitions
        val registry = createKoogToolRegistry(blueprints, executeTool = {
            AssistantToolResult(JsonObject(emptyMap()))
        })
        val phoneControl = registry.getTool("phone_control").descriptor
        val action = phoneControl.requiredParameters.single { it.name == "action" }
        val actionValues = (action.type as ToolParameterType.Enum).entries.toSet()

        assertTrue(actionValues.containsAll(setOf("read_screen", "tap", "open_app")))
        val description = (phoneControl.optionalParameters + phoneControl.requiredParameters)
            .single { it.name == "message" }
            .description
        assertTrue(description.contains("Notification text"))

        val multimediaSchema = ToolRegistry.find("multimedia_management")!!
            .parameters.toKotlinxJsonObject()
            .getValue("properties").jsonObject
            .getValue("limit").jsonObject
        assertEquals("integer", multimediaSchema.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun `Koog tool execution delegates typed arguments and returns the structured result`() =
        runBlocking {
            var received: FunctionCall? = null
            val blueprint = ToolRegistry.find("device_management")
                ?: error("Device management must be registered.")
            val registry = createKoogToolRegistry(listOf(blueprint), executeTool = { call ->
                received = call
                AssistantToolResult(buildJsonObject { put("result", "ok") })
            })
            val tool = registry.getTool(blueprint.name) as AgentTool<DeviceManagementArgs>
            val arguments = buildJsonObject {
                put("action", "get_current_time")
                put("timezone", "UTC")
            }

            val result = tool.execute(
                DeviceManagementArgs(action = DeviceAction.get_current_time, timezone = "UTC"),
            )

            assertEquals(blueprint.name, received?.name)
            assertEquals(arguments, received?.args)
            assertEquals("""{"result":"ok"}""", result.output)
        }

    @Test
    fun `plain text tool results reach the model without JSON wrappers`() = runBlocking {
        val blueprint = ToolRegistry.find("termux_command")
            ?: error("Termux command must be registered.")
        val registry = createKoogToolRegistry(listOf(blueprint), executeTool = {
            AssistantToolResult(
                response = buildJsonObject { put("output", "hello\nworld") },
                text = "hello\nworld",
            )
        })
        val tool = registry.getTool(blueprint.name) as AgentTool<TermuxCommandArgs>

        val result = tool.execute(
            TermuxCommandArgs(
                action = TermuxCommandAction.run_command,
                command = "echo hello",
            ),
        )

        assertEquals("hello\nworld", result.output)
    }

    @Test
    fun `Termux package operations auto run while risky commands need approval`() {
        val blueprints = ToolRegistry.definitions
        val registry = createKoogToolRegistry(blueprints, executeTool = {
            AssistantToolResult(JsonObject(emptyMap()))
        })
        val terminalTool = registry.getTool("termux_command") as AgentTool<*>
        val ordinaryTool = registry.getTool("device_management") as AgentTool<*>
        val packageInstall = """{"action":"run_command","command":"pkg install python"}"""
        val scriptExecution = """{"action":"run_command","command":"bash setup.sh"}"""
        val outsideScript = """{"action":"run_command","command":"bash /sdcard/setup.sh"}"""
        val phoneData = """{"action":"run_command","command":"termux-sms-list"}"""
        val systemRoot = """{"action":"run_command","command":"su"}"""
        val packageAction = """{"action":"install_package","package":"python"}"""

        assertFalse(terminalTool.requiresApproval(packageInstall))
        assertFalse(terminalTool.requiresApproval(packageAction))
        assertFalse(terminalTool.requiresApproval(scriptExecution))
        assertTrue(terminalTool.requiresApproval(outsideScript))
        assertTrue(terminalTool.requiresApproval(phoneData))
        assertFalse(terminalTool.requiresApproval(systemRoot))
        assertFalse(ordinaryTool.requiresApproval("{}"))
        assertEquals(TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS, terminalTool.executionTimeoutMillis)
        assertEquals(null, ordinaryTool.executionTimeoutMillis)
    }

    @Test
    fun `sensitive command permission skips approval for risky Termux commands`() {
        val registry = createKoogToolRegistry(
            blueprints = ToolRegistry.definitions,
            executeTool = { AssistantToolResult(JsonObject(emptyMap())) },
            allowSensitiveCommands = true,
        )
        val allowedTool = registry.getTool("termux_command") as AgentTool<*>
        val outsideScript = """{"action":"run_command","command":"bash /sdcard/setup.sh"}"""
        val phoneData = """{"action":"run_command","command":"termux-sms-list"}"""
        val systemRoot = """{"action":"run_command","command":"su"}"""

        assertFalse(allowedTool.requiresApproval(outsideScript))
        assertFalse(allowedTool.requiresApproval(phoneData))
        assertFalse(allowedTool.requiresApproval(systemRoot))
    }
}
