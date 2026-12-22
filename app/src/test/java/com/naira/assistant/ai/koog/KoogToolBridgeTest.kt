package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolParameterType
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.SkillTools
import com.naira.assistant.ai.core.InputSchema
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoogToolBridgeTest {

    @Test
    fun `all app tool specifications register with Koog and keep required parameters`() {
        val specifications = ToolRegistry.definitions + SkillTools.definitions()
        val registry = createKoogToolRegistry(specifications) {
            AssistantToolResult(JsonObject(emptyMap()))
        }

        assertEquals(specifications.map(ToolSpec::name), registry.tools.map { it.name })
        specifications.forEach { specification ->
            val descriptor = registry.getTool(specification.name).descriptor
            assertEquals(specification.name, descriptor.name)
            val required = (specification.parameters.toKotlinxJsonObject()["required"] as? JsonArray)
                .orEmpty()
                .map { it.jsonPrimitive.content }
                .toSet()
            assertEquals(required, descriptor.requiredParameters.map { it.name }.toSet())
        }
    }

    @Test
    fun `Koog descriptor preserves grouped action enum and schema constraints`() {
        val specifications = ToolRegistry.definitions + SkillTools.definitions()
        val registry = createKoogToolRegistry(specifications) {
            AssistantToolResult(JsonObject(emptyMap()))
        }
        val phoneControl = registry.getTool("phone_control").descriptor
        val action = phoneControl.requiredParameters.single { it.name == "action" }
        val actionValues = (action.type as ToolParameterType.Enum).entries.toSet()

        assertTrue(actionValues.containsAll(setOf("read_screen", "tap", "open_app")))

        val multimediaSpec = specifications.single { it.name == "multimedia_management" }
        val multimediaTool = registry.getTool("multimedia_management") as KoogAssistantTool
        val providerSchema = (multimediaTool.toAssistantTool(false).parameters() as InputSchema.Obj)
            .properties
        val limit = providerSchema.getValue("limit").jsonObject
        val originalLimit = multimediaSpec.parameters.toKotlinxJsonObject()
            .getValue("properties")
            .jsonObject
            .getValue("limit")

        assertEquals(originalLimit, limit)
    }

    @Test
    fun `Koog tool execution delegates the original arguments and returns the structured result`() =
        runBlocking {
            var received: FunctionCall? = null
            val specification = ToolRegistry.find("device_management")
                ?: error("Device management must be registered.")
            val registry = createKoogToolRegistry(listOf(specification)) { call ->
                received = call
                AssistantToolResult(buildJsonObject { put("result", "ok") })
            }
            val tool = registry.getTool(specification.name) as KoogAssistantTool
            val arguments = buildJsonObject {
                put("action", "get_current_time")
                put("timezone", "UTC")
            }

            val result = tool.execute(arguments)

            assertEquals(specification.name, received?.name)
            assertEquals(arguments, received?.args)
            assertEquals("""{"result":"ok"}""", result.response.toString())
        }

    @Test
    fun `plain text tool results reach the model without JSON wrappers`() = runBlocking {
        val specification = ToolRegistry.find("termux_command")
            ?: error("Termux command must be registered.")
        val registry = createKoogToolRegistry(listOf(specification)) {
            AssistantToolResult(
                response = buildJsonObject { put("output", "hello\nworld") },
                text = "hello\nworld",
            )
        }
        val tool = (registry.getTool(specification.name) as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)

        val parts = tool.execute(
            buildJsonObject {
                put("action", "run_command")
                put("command", "echo hello")
            },
        )

        val textPart = parts.filterIsInstance<com.naira.assistant.ai.chat.UIMessagePart.Text>().single()
        assertEquals("hello\nworld", textPart.text)
    }

    @Test
    fun `Termux package operations auto run while risky commands need approval`() {
        val specifications = ToolRegistry.definitions
        val registry = createKoogToolRegistry(specifications) {
            AssistantToolResult(JsonObject(emptyMap()))
        }
        val terminalTool = (registry.getTool("termux_command") as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)
        val ordinaryTool = (registry.getTool("device_management") as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)
        val packageInstall = buildJsonObject {
            put("action", "run_command")
            put("command", "pkg install python")
        }
        val scriptExecution = buildJsonObject {
            put("action", "run_command")
            put("command", "bash setup.sh")
        }
        val outsideScript = buildJsonObject {
            put("action", "run_command")
            put("command", "bash /sdcard/setup.sh")
        }
        val phoneData = buildJsonObject {
            put("action", "run_command")
            put("command", "termux-sms-list")
        }
        val systemRoot = buildJsonObject {
            put("action", "run_command")
            put("command", "su")
        }
        val packageAction = buildJsonObject {
            put("action", "install_package")
            put("package", "python")
        }

        assertFalse(terminalTool.needsApproval(packageInstall))
        assertFalse(terminalTool.needsApproval(packageAction))
        assertFalse(terminalTool.needsApproval(scriptExecution))
        assertTrue(terminalTool.needsApproval(outsideScript))
        assertTrue(terminalTool.needsApproval(phoneData))
        assertFalse(terminalTool.needsApproval(systemRoot))
        assertFalse(ordinaryTool.needsApproval(buildJsonObject {}))
        assertEquals(TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS, terminalTool.executionTimeoutMillis)
        assertEquals(null, ordinaryTool.executionTimeoutMillis)
    }
}
