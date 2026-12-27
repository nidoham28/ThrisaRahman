package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the independent-tool architecture: every *Management class is a provider of separate
 * tools, the registry flattens them without a grouped action enum, and ToolManager applies the
 * shared policy around each tool's own handler.
 */
class ManagedToolArchitectureTest {

    @Test
    fun `every managed tool carries its own definition and handler`() {
        val provider = object : ToolManagement() {
            override val tools: List<ManagedTool> = listOf(
                managedTool(
                    name = "alpha",
                    description = "Does the alpha thing.",
                    parameters = ToolParameters(
                        properties = mapOf("value" to ToolProperty("string", "Value to echo.")),
                        required = listOf("value"),
                    ),
                    execute = { _, _ -> ToolResults.fromJson(kotlinx.serialization.json.buildJsonObject { }) },
                ),
                managedTool(
                    name = "beta",
                    description = "Does the beta thing.",
                    execute = { _, _ -> ToolResults.fromJson(kotlinx.serialization.json.buildJsonObject { }) },
                ),
            )
        }

        assertTrue(provider.handles("alpha"))
        assertTrue(provider.handles("beta"))
        assertFalse(provider.handles("gamma"))
        assertNull(provider.tool("gamma"))
        assertEquals(listOf("alpha", "beta"), provider.definitions.map { it.function.name })
        assertEquals(listOf("value"), provider.definitions.first().function.parameters.required)
    }

    @Test
    fun `registry derives metadata from independent tools rather than grouped names`() {
        val tools = ToolRegistry.tools
        assertTrue(tools.isNotEmpty())
        assertEquals(tools.map(ManagedTool::name).toSet().size, tools.size)

        val deviceProvider = ToolRegistry.providerFor("control_wifi")
        assertNotNull(deviceProvider)
        assertEquals(ToolRegistry.providerFor("get_current_time"), deviceProvider)
        assertFalse(ToolRegistry.providerFor("read_screen") == deviceProvider)

        // No tool name keeps the old grouped suffix.
        listOf(
            "notes_management", "todo_management", "calendar_management", "alarm_management",
            "reminder_management", "device_management", "multimedia_management", "communicate_management",
            "memory_management", "terminal_management",
        ).forEach { grouped ->
            assertNull(ToolRegistry.tool(grouped))
        }
    }

    @Test
    fun `search and plugin filtering still work over the flattened definitions`() {
        val found = ToolRegistry.search("weather forecast", topK = 3)
        assertTrue(found.any { it.function.name == "live_weather_report" })

        val withoutPlugin = ToolRegistry.definitionsForInstalledCustomPlugins(emptySet()).map { it.function.name }
        assertFalse("live_weather_report" in withoutPlugin)
        assertFalse("get_live_cricket_scores" in withoutPlugin)

        val withCricket = ToolRegistry.definitionsForInstalledCustomPlugins(setOf("cricket")).map { it.function.name }
        assertTrue("get_live_cricket_scores" in withCricket)
        assertFalse("live_weather_report" in withCricket)
    }
}
