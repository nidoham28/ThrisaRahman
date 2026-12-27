package com.naira.assistant.tool

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.parameters
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneControlToolSchemaTest {

    @Test
    fun `phone actions share one registered schema`() {
        val phoneControl = requireNotNull(ToolRegistry.find("phone_control"))
        val parameters = phoneControl.parameters
        val properties = parameters.getValue("properties").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }.toSet()

        assertEquals(
            setOf(
                "read_screen",
                "tap",
                "long_press",
                "set_text",
                "scroll",
                "swipe",
                "back",
                "home",
                "recents",
                "notifications",
                "quick_settings",
                "list_apps",
                "open_app",
                "capture_screen",
                "phone_alert_control",
                "show_notification",
                "show_toast",
            ),
            actions,
        )
        assertEquals(
            listOf("action"),
            parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue("operation" in properties)
        assertTrue("app_name" in properties)
        assertTrue("message" in properties)
        assertNull(ToolRegistry.find("capture_screen"))
        assertNull(ToolRegistry.find("read_screen_text"))
        assertNull(ToolRegistry.find("perform_screen_action"))
        assertNull(ToolRegistry.find("list_installed_apps"))
        assertNull(ToolRegistry.find("open_app"))
        assertNull(ToolRegistry.find("phone_alert_control"))
        assertNull(ToolRegistry.find("show_notification"))
    }
}
