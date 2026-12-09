package com.naira.assistant.core.tools.definition

import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceManagementToolSchemaTest {

    @Test
    fun `all device capabilities are actions on the management tool`() {
        val deviceTool = ToolRegistry.find("device_management")
            ?: error("Device management must be registered.")
        val parameters = deviceTool.parameters.toKotlinxJsonObject()
        val properties = parameters.getValue("properties").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet()

        assertEquals(
            setOf(
                "get_current_time",
                "get_device_info",
                "control_flashlight",
                "control_bluetooth",
                "control_wifi",
                "check_app_installed",
            ),
            actions,
        )
        assertTrue(properties.containsKey("operation"))
        assertTrue(properties.containsKey("timezone"))
        assertTrue(properties.containsKey("category"))
        assertTrue(properties.containsKey("app_name"))
        assertTrue(properties.containsKey("package_name"))
        assertEquals(
            setOf("turn_on", "turn_off", "check_status"),
            properties.getValue("operation").jsonObject
                .getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet(),
        )
        listOf(
            "get_current_time",
            "get_device_info",
            "control_flashlight",
            "control_bluetooth",
            "control_wifi",
            "list_installed_apps",
            "check_app_installed",
            "open_app",
        ).forEach { oldToolName ->
            assertEquals(null, ToolRegistry.find(oldToolName))
        }
    }

    @Test
    fun `app listing and launch are consolidated under phone control`() {
        val phoneTool = ToolRegistry.find("phone_control")
            ?: error("Phone control must be registered.")
        val properties = phoneTool
            .parameters.toKotlinxJsonObject()
            .getValue("properties")
            .jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet()
        val limit = properties.getValue("limit").jsonObject

        assertTrue("list_apps" in actions)
        assertTrue("open_app" in actions)
        assertEquals(1, limit.getValue("minimum").jsonPrimitive.intOrNull)
        assertEquals(100, limit.getValue("maximum").jsonPrimitive.intOrNull)
        assertEquals(50, limit.getValue("default").jsonPrimitive.intOrNull)
    }
}
