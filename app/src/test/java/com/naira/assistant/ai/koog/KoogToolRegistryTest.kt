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
    fun `Koog descriptor preserves grouped action enum and property descriptions`() {
        val registry = createKoogToolRegistry(ToolRegistry.definitions, executeTool = { _, _ ->
            ToolExecutionResult(text = JsonObject(emptyMap()).toString())
        })
        val phoneControl = registry.getTool("phone_control").descriptor
        val action = phoneControl.requiredParameters.single { it.name == "action" }
        val actionValues = (action.type as ToolParameterType.Enum).entries.toSet()

        assertTrue(actionValues.containsAll(setOf("read_screen", "tap", "open_app")))
        val description = (phoneControl.optionalParameters + phoneControl.requiredParameters)
            .single { it.name == "message" }
            .description
        assertTrue(description.contains("Notification text"))
    }

    @Test
    fun `Koog tool execution delegates arguments and returns the structured result`() =
        runBlocking {
            var receivedName: String? = null
            var receivedArgs: JsonObject? = null
            val definition = ToolRegistry.find("device_management")
                ?: error("Device management must be registered.")
            val registry = createKoogToolRegistry(listOf(definition), executeTool = { name, args ->
                receivedName = name
                receivedArgs = args
                ToolExecutionResult(text = buildJsonObject { put("result", "ok") }.toString())
            })
            val tool = registry.getTool(definition.name) as ProviderTool
            val arguments = buildJsonObject {
                put("action", "get_current_time")
                put("timezone", "UTC")
            }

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
