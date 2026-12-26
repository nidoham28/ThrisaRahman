package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolParameterType
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.SkillTools
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.LookupArgs
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.builtin.DeviceAction
import com.naira.assistant.tool.builtin.DeviceManagementArgs
import com.naira.assistant.tool.domain.AgentTool
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.naira.assistant.tool.lookupBlueprint
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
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
        val blueprint = lookupBlueprint()
        val registry = createKoogToolRegistry(listOf(blueprint), executeTool = {
            AssistantToolResult(
                response = buildJsonObject { put("output", "hello\nworld") },
                text = "hello\nworld",
            )
        })
        val tool = registry.getTool(blueprint.name) as AgentTool<LookupArgs>

        val result = tool.execute(LookupArgs(query = "hello"))

        assertEquals("hello\nworld", result.output)
    }
}
