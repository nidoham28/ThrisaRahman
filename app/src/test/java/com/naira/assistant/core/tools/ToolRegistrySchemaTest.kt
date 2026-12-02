package com.naira.assistant.core.tools

import com.naira.assistant.ai.AgentOrchestrator
import com.naira.assistant.ai.coreToolDefinitions
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRegistrySchemaTest {

    @Test
    fun `all required arguments exist in registered tool schemas`() {
        val tools = ToolRegistry.definitions

        assertTrue(tools.isNotEmpty())
        assertTrue(tools.map { it.name }.toSet().size == tools.size)

        tools.forEach { tool ->
            val properties = tool.parameters["properties"] as? JsonObject
                ?: error("${tool.name} must declare object properties.")
            val required = tool.parameters["required"]?.jsonArray.orEmpty()

            required.forEach { argument ->
                val name = argument.jsonPrimitive.content
                assertTrue(
                    "${tool.name} requires undeclared argument '$name'.",
                    properties.containsKey(name),
                )
            }
        }
    }

    @Test
    fun `all exposed tools use the universal description sections`() {
        val sectionHeadings = listOf(
            "**Purpose:**",
            "**Mandatory trigger:**",
            "**No guessing:**",
            "**Do not use (negative rule):**",
            "**Prerequisites:**",
        )
        val tools = ToolRegistry.definitions + AgentOrchestrator.toolDefinition()

        assertTrue(tools.isNotEmpty())
        tools.forEach { tool ->
            sectionHeadings.forEach { heading ->
                assertTrue(
                    "${tool.name} is missing '$heading'.",
                    tool.description.contains(heading),
                )
            }
        }
    }

    @Test
    fun `all result limits are bounded and have an in-range default`() {
        val limits = ToolRegistry.definitions.mapNotNull { tool ->
            val properties = tool.parameters["properties"]?.jsonObject
            properties?.get("limit")?.let { tool.name to it.jsonObject }
        }

        assertTrue(limits.isNotEmpty())
        limits.forEach { (toolName, schema) ->
            val minimum = schema.getValue("minimum").jsonPrimitive.intOrNull
                ?: error("$toolName limit needs an integer minimum.")
            val maximum = schema.getValue("maximum").jsonPrimitive.intOrNull
                ?: error("$toolName limit needs an integer maximum.")
            val default = schema.getValue("default").jsonPrimitive.intOrNull
                ?: error("$toolName limit needs an integer default.")

            assertTrue("$toolName has an invalid limit range.", minimum > 0 && minimum <= maximum)
            assertTrue("$toolName limit default is out of range.", default in minimum..maximum)
        }
    }

    @Test
    fun `email lookup tool accepts a required query`() {
        val tool = ToolRegistry.definitions.single { it.name == "find_email_contact" }
        val properties = tool.parameters.getValue("properties").jsonObject
        val query = properties.getValue("query").jsonObject

        assertTrue(query.getValue("type").jsonPrimitive.content == "string")
        assertTrue(tool.parameters.getValue("required").jsonArray.any {
            it.jsonPrimitive.content == "query"
        })
    }

    @Test
    fun `terminal calculator accepts arbitrary variable names`() {
        val tool = ToolRegistry.definitions.single { it.name == "terminal_calculate" }
        val variables = tool.parameters.getValue("properties").jsonObject
            .getValue("variables").jsonObject

        assertTrue(variables.getValue("type").jsonPrimitive.content == "object")
        assertTrue(variables.getValue("additionalProperties").jsonObject
            .getValue("type").jsonPrimitive.content == "integer")
    }

    @Test
    fun `tool selection is never capped`() {
        // Discovery must be able to surface every tool, so its count argument has a floor but
        // no ceiling. A `maximum` here would reintroduce a cap on which tools the model can see.
        val topK = coreToolDefinitions()
            .single { it.name == "discover_tools" }
            .parameters.getValue("properties").jsonObject
            .getValue("top_k").jsonObject

        assertTrue(topK.containsKey("minimum"))
        assertTrue(
            "discover_tools top_k must not be capped.",
            !topK.containsKey("maximum"),
        )
    }

    @Test
    fun `the live model is offered every registered tool`() {
        // Independent of the text pipeline's discovery indirection: a live session declares
        // concrete tools, so any dropped declaration is an uncallable action.
        val declared = com.naira.assistant.core.sound.VoiceSessionFactory
            .liveFunctionDeclarations(ToolRegistry.definitions)
            .map { it.name }
            .toSet()

        assertEquals(ToolRegistry.definitions.map { it.name }.toSet(), declared)
    }

    @Test
    fun `discovery can return the entire inventory for any wording`() {
        // The point of asking for more results than exist is "show me everything", so an
        // unrelated query must still surface every tool: nothing may be silently unreachable.
        val engine = ToolSearchEngine(ToolRegistry.definitions)
        val all = engine.search("zzz nonsense query with no overlap", topK = Int.MAX_VALUE)

        assertEquals(ToolRegistry.definitions.size, all.size)
        assertTrue(ToolRegistry.definitions.all { tool -> all.any { it.name == tool.name } })
    }
}
