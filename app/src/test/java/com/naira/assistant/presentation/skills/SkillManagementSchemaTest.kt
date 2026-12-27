package com.naira.assistant.presentation.skills

import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the five-tool schema contract of the Markdown skill library, matching Agora's skill
 * tools: list, read, create, edit, and delete.
 */
class SkillManagementSchemaTest {

    @Test
    fun `skills expose exactly the five independent tools`() {
        val expected = mapOf(
            "skill_list" to emptyList<String>(),
            "skill_read" to emptyList(),
            "skill_create" to listOf("name", "content"),
            "skill_edit" to listOf("name", "operation"),
            "skill_delete" to listOf("name"),
        )

        expected.forEach { (name, required) ->
            val tool = ToolRegistry.find(name)
                ?: error("'$name' must be registered as an independent skill tool.")
            val properties = tool.parameters.getValue("properties").jsonObject
            val requiredNames = (tool.parameters["required"] as? kotlinx.serialization.json.JsonArray)
                .orEmpty().map { it.jsonPrimitive.content }
            assertEquals(name, required, requiredNames)
            assertFalse("$name must not expose an action enum.", "action" in properties)
            assertTrue("$name must have a meaningful description.", tool.description.length > 20)
        }
        assertFalse(ToolRegistry.definitions.any { it.function.name == "find_skills" })
        assertFalse(ToolRegistry.definitions.any { it.function.name == "get_skill" })
    }

    @Test
    fun `skill_edit declares every operation and field`() {
        val tool = ToolRegistry.find("skill_edit") ?: error("skill_edit missing")
        val properties = tool.parameters.getValue("properties").jsonObject
        val operations = properties.getValue("operation").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }

        assertEquals(listOf("replace", "patch", "rename", "describe"), operations)
        assertTrue(properties.containsKey("content"))
        assertTrue(properties.containsKey("old_string"))
        assertTrue(properties.containsKey("new_string"))
        assertTrue(properties.containsKey("new_name"))
        assertTrue(properties.containsKey("description"))
    }

    @Test
    fun `skill tools are settings-gated and hide when skill access is off`() {
        SkillManagement.tools.forEach { tool ->
            assertTrue("${tool.name} must require settings permission.", tool.settingsPermissionRequired)
            assertTrue("${tool.name} must be bounded to local IO.", tool.ioBound)
        }
    }
}
