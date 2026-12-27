package com.naira.assistant.tool

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneControlToolSchemaTest {

    @Test
    fun `phone capabilities are independent tools with no grouped phone_control`() {
        val expected = setOf(
            "read_screen", "capture_screen", "tap_screen", "long_press_screen", "set_text",
            "scroll_screen", "swipe_screen", "navigate_back", "navigate_home", "open_recents",
            "open_notifications", "open_quick_settings", "list_installed_apps", "open_app",
            "control_phone_alert", "show_notification", "show_toast",
        )

        expected.forEach { name ->
            val tool = ToolRegistry.find(name)
                ?: error("'$name' must be registered as an independent phone tool.")
            val properties = tool.parameters.getValue("properties").jsonObject
            assertTrue("$name must not expose an action enum.", "action" !in properties)
            assertTrue("$name must carry a description.", tool.function.description.isNotBlank())
        }
        assertNull("phone_control must no longer exist.", ToolRegistry.find("phone_control"))
    }

    @Test
    fun `tap and text tools declare their required arguments`() {
        val tap = ToolRegistry.find("tap_screen") ?: error("tap_screen missing")
        val tapProperties = tap.parameters.getValue("properties").jsonObject
        assertTrue("x" in tapProperties)
        assertTrue("y" in tapProperties)
        assertTrue("target" in tapProperties)
        assertTrue("tap_count" in tapProperties)

        val text = ToolRegistry.find("set_text") ?: error("set_text missing")
        assertEquals(
            listOf("text"),
            text.parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue("target" in text.parameters.getValue("properties").jsonObject)
    }

    @Test
    fun `phone alert tool declares its operation enum`() {
        val alert = ToolRegistry.find("control_phone_alert")
            ?: error("control_phone_alert missing")
        val properties = alert.parameters.getValue("properties").jsonObject
        val operation = properties.getValue("operation").jsonObject
        assertEquals(
            setOf("start", "stop"),
            operation.getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet(),
        )
        assertNotNull(properties["sound"])
        assertNotNull(properties["duration_seconds"])
    }
}
