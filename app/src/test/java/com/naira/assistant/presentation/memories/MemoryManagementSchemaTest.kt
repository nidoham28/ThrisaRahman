package com.naira.assistant.presentation.memories

import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the six-tool schema contract of the category-based Markdown memory library: remember,
 * list, read, write, edit and delete, each independent with no grouped action enum.
 */
class MemoryManagementSchemaTest {

    @Test
    fun `memory capabilities are independent tools`() {
        val expected = mapOf(
            "memory_remember" to listOf("operations"),
            "memory_list" to emptyList<String>(),
            "memory_read" to emptyList(),
            "memory_write" to listOf("name", "content"),
            "memory_edit" to listOf("name", "operation"),
            "memory_delete" to listOf("name"),
        )

        expected.forEach { (name, required) ->
            val tool = ToolRegistry.find(name)
                ?: error("'$name' must be registered as an independent memory tool.")
            val properties = tool.parameters.getValue("properties").jsonObject
            assertFalse("$name must not expose an action enum.", "action" in properties)
            val requiredNames = (tool.parameters["required"] as? kotlinx.serialization.json.JsonArray)
                .orEmpty().map { it.jsonPrimitive.content }
            assertEquals(name, required, requiredNames)
            assertTrue("$name must have a meaningful description.", tool.description.length > 20)
        }
        assertNull("memory_management must no longer exist.", ToolRegistry.find("memory_management"))
        listOf(
            "create_memory", "read_memory", "update_memory", "delete_memory",
            "list_memories", "search_memories",
        ).forEach { old ->
            assertNull("Old record tool '$old' must be gone.", ToolRegistry.find(old))
        }
    }

    @Test
    fun `memory_remember declares category extraction actions`() {
        val tool = ToolRegistry.find("memory_remember") ?: error("memory_remember missing")
        val operations = tool.parameters.getValue("properties").jsonObject
            .getValue("operations").jsonObject
        val item = operations.getValue("items").jsonObject
        val properties = item.getValue("properties").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }
        val required = item.getValue("required").jsonArray.map { it.jsonPrimitive.content }

        assertEquals(listOf("insert", "update", "remove", "merge"), actions)
        assertEquals(listOf("category", "action"), required)
        assertTrue(properties.containsKey("content"))
        assertTrue(properties.containsKey("match"))
    }

    @Test
    fun `memory_edit declares every operation and field`() {
        val tool = ToolRegistry.find("memory_edit") ?: error("memory_edit missing")
        val properties = tool.parameters.getValue("properties").jsonObject
        val operations = properties.getValue("operation").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }

        assertEquals(listOf("append", "patch", "rename", "describe"), operations)
        assertTrue(properties.containsKey("text"))
        assertTrue(properties.containsKey("old_string"))
        assertTrue(properties.containsKey("new_string"))
        assertTrue(properties.containsKey("new_name"))
        assertTrue(properties.containsKey("description"))
    }

    @Test
    fun `memory tools are settings-gated and bounded to local IO`() {
        MemoryManagement.tools.forEach { tool ->
            assertTrue("${tool.name} must require settings permission.", tool.settingsPermissionRequired)
            assertTrue("${tool.name} must be bounded to local IO.", tool.ioBound)
        }
    }
}
