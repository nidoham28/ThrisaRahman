package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolParameterType
import com.naira.assistant.ai.SkillTools
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.name
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.lookupDefinition
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoogToolRegistryTest {

    @Test
    fun `all tool definitions register with Koog and keep required parameters`() {
        val definitions =
            ToolRegistry.definitions + SkillTools.definitions(ToolRegistry.definitions.map { it.name }.toSet())
        val registry = createKoogToolRegistry(definitions, executeTool = { _, _ ->
            ToolExecutionResult(text = JsonObject(emptyMap()).toString())
        })

        assertEquals(definitions.map { it.name }, registry.tools.map { it.name })
        definitions.forEach { definition ->
            val descriptor = registry.getTool(definition.name).descriptor
            assertEquals(definition.name, descriptor.name)
            assertEquals(
                definition.function.parameters.required.toSet(),
                descriptor.requiredParameters.map { it.name }.toSet(),
            )
        }
    }

    @Test
    fun `Koog descriptor preserves parameter enums and property descriptions`() {
        val registry = createKoogToolRegistry(ToolRegistry.definitions, executeTool = { _, _ ->
            ToolExecutionResult(text = JsonObject(emptyMap()).toString())
        })
        val switch = registry.getTool("control_wifi").descriptor
        val operation = switch.requiredParameters.single { it.name == "operation" }
        val operationValues = (operation.type as ToolParameterType.Enum).entries.toSet()

        assertTrue(operationValues.containsAll(setOf("turn_on", "turn_off", "check_status")))
        val notification = registry.getTool("show_notification").descriptor
        val description = (notification.optionalParameters + notification.requiredParameters)
            .single { it.name == "message" }
            .description
        assertTrue(description.contains("Notification text"))

        // Independent tools do not expose a grouped action parameter.
        val tap = registry.getTool("tap_screen").descriptor
        assertFalse((tap.optionalParameters + tap.requiredParameters).any { it.name == "action" })
    }

    @Test
    fun `Koog tool execution delegates arguments and returns the structured result`() =
        runBlocking {
            var receivedName: String? = null
            var receivedArgs: JsonObject? = null
            val definition = ToolRegistry.find("get_current_time")
                ?: error("get_current_time must be registered.")
            val registry = createKoogToolRegistry(listOf(definition), executeTool = { name, args ->
                receivedName = name
                receivedArgs = args
                ToolExecutionResult(text = buildJsonObject { put("result", "ok") }.toString())
            })
            val tool = registry.getTool(definition.name) as ProviderTool
            val arguments = buildJsonObject { put("timezone", "UTC") }

            val result = tool.execute(arguments)

            assertEquals(definition.name, receivedName)
            assertEquals(arguments, receivedArgs)
            assertEquals("""{"result":"ok"}""", result.text)
        }

    @Test
    fun `plain text tool results reach the model without JSON wrappers`() = runBlocking {
        val definition = lookupDefinition()
        val registry = createKoogToolRegistry(listOf(definition), executeTool = { _, _ ->
            ToolExecutionResult(
                text = "hello\nworld",
                response = buildJsonObject { put("output", "hello\nworld") },
            )
        })
        val tool = registry.getTool(definition.name) as ProviderTool

        val result = tool.execute(buildJsonObject { put("query", "hello") })

        assertEquals("hello\nworld", result.text)
    }
}
