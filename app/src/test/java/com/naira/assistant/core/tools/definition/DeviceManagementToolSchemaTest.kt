package com.naira.assistant.core.tools.definition

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceManagementToolSchemaTest {

    @Test
    fun `device capabilities are independent tools with no grouped action enum`() {
        val expected = mapOf(
            "get_current_time" to setOf("timezone"),
            "get_device_info" to setOf("category"),
            "control_flashlight" to setOf("operation"),
            "control_bluetooth" to setOf("operation"),
            "control_wifi" to setOf("operation"),
            "check_app_installed" to setOf("app_name", "package_name"),
        )

        expected.forEach { (name, requiredPropertyNames) ->
            val tool = ToolRegistry.find(name)
                ?: error("'$name' must be registered as an independent device tool.")
            val properties = tool.parameters.getValue("properties").jsonObject
            assertTrue("$name must not expose an action enum.", "action" !in properties)
            requiredPropertyNames.forEach { property ->
                assertTrue("$name must declare '$property'.", property in properties)
            }
        }
        assertNull("device_management must no longer exist.", ToolRegistry.find("device_management"))
        assertNull("phone_control must no longer exist.", ToolRegistry.find("phone_control"))
    }

    @Test
    fun `device switches declare the three switch operations`() {
        listOf("control_flashlight", "control_bluetooth", "control_wifi").forEach { name ->
            val tool = ToolRegistry.find(name) ?: error("$name missing")
            val operation = tool.parameters.getValue("properties").jsonObject
                .getValue("operation").jsonObject
            assertEquals(
                setOf("turn_on", "turn_off", "check_status"),
                operation.getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet(),
            )
            assertEquals(
                listOf("operation"),
                tool.parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content },
            )
        }
    }

    @Test
    fun `app listing and launch are independent phone tools`() {
        listOf("list_installed_apps", "open_app", "check_app_installed").forEach { name ->
            val tool = ToolRegistry.find(name) ?: error("$name missing")
            assertTrue(
                "$name must declare object properties.",
                tool.parameters.getValue("properties").jsonObject.isNotEmpty(),
            )
        }
        val openApp = ToolRegistry.find("open_app")!!
        val properties = openApp.parameters.getValue("properties").jsonObject
        assertTrue("app_name" in properties)
        assertTrue("package_name" in properties)
    }
}
