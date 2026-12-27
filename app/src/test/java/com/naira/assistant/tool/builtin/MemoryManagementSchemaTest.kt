package com.naira.assistant.tool.builtin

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

/** Memory tools are independent tools with their own schemas and no grouped action enum. */
class MemoryManagementSchemaTest {

    @Test
    fun `memory capabilities are independent tools`() {
        val expected = mapOf(
            "create_memory" to listOf("content"),
            "read_memory" to listOf("record_id"),
            "update_memory" to listOf("record_id", "content"),
            "delete_memory" to listOf("record_id"),
            "list_memories" to emptyList(),
            "search_memories" to listOf("query"),
        )

        expected.forEach { (name, required) ->
            val tool = ToolRegistry.find(name)
                ?: error("'$name' must be registered as an independent memory tool.")
            val properties = tool.parameters.getValue("properties").jsonObject
            assertFalse("$name must not expose an action enum.", "action" in properties)
            val required = (tool.parameters["required"] as? kotlinx.serialization.json.JsonArray)
                .orEmpty().map { it.jsonPrimitive.content }
            assertEquals(name, expected.getValue(name), required)
        }
        assertNull("memory_management must no longer exist.", ToolRegistry.find("memory_management"))
    }

    @Test
    fun `memory tools are settings-gated and describe their purpose`() {
        listOf(
            "create_memory", "read_memory", "update_memory", "delete_memory",
            "list_memories", "search_memories",
        ).forEach { name ->
            assertTrue("$name must require settings permission.", name in ToolRegistry.settingsPermissionRequiredNames)
            assertTrue(ToolRegistry.find(name)!!.description.isNotBlank())
        }
    }
}
