package com.naira.assistant.core.tools

import com.naira.assistant.ai.AgentOrchestrator
import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.util.ToolSearchEngine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRegistrySchemaTest {

    @Test
    fun `all required arguments exist in registered tool schemas`() {
        val tools = ToolRegistry.definitions

        assertTrue(tools.isNotEmpty())
        assertTrue(tools.map { it.name }.toSet().size == tools.size)

        tools.forEach { tool ->
            val parameters = tool.parameters
            val properties = parameters["properties"] as? JsonObject
                ?: error("${tool.name} must declare object properties.")
            val required = parameters["required"]?.jsonArray.orEmpty()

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
    fun `removed terminal and workspace tools are not exposed to the assistant`() {
        assertNull(ToolRegistry.find("termux_command"))
        assertNull(ToolRegistry.find("web_browser"))
        assertNull(ToolRegistry.find("terminal_find_tool"))
        assertNull(ToolRegistry.find("terminal_calculate"))
    }

    @Test
    fun `every capability is an independent tool with no action enum`() {
        listOf(
            "notes_management", "todo_management", "calendar_management", "alarm_management",
            "reminder_management", "device_management", "phone_control", "multimedia_management",
            "communicate_management", "live_cricket_report", "wikipedia_management",
            "random_management", "terminal_management", "memory_management",
        ).forEach { grouped ->
            assertNull("$grouped must no longer be a single grouped tool.", ToolRegistry.find(grouped))
        }
    }

    @Test
    fun `grouped capabilities are split into their named independent tools`() {
        val expected = setOf(
            // Notes
            "read_note", "create_note", "update_note", "delete_note", "list_notes", "search_notes",
            // Todo
            "read_todo", "create_todo", "update_todo", "delete_todo", "list_todos", "search_todos",
            "mark_todo_done", "mark_todo_undone",
            // Calendar
            "create_calendar_event", "list_calendar_events", "get_calendar_event",
            "update_calendar_event", "delete_calendar_event",
            // Alarms
            "create_alarm", "read_alarm", "list_alarms", "update_alarm", "delete_alarm",
            "set_timer", "show_alarms",
            // Reminders
            "create_reminder", "read_reminder", "update_reminder", "delete_reminder",
            "list_reminders", "search_reminders", "snooze_reminder", "mark_reminder_done",
            // Memory
            "create_memory", "read_memory", "update_memory", "delete_memory",
            "list_memories", "search_memories",
            // Device
            "get_current_time", "get_device_info", "control_flashlight", "control_bluetooth",
            "control_wifi", "check_app_installed",
            // Phone
            "read_screen", "capture_screen", "tap_screen", "long_press_screen", "set_text",
            "scroll_screen", "swipe_screen", "navigate_back", "navigate_home", "open_recents",
            "open_notifications", "open_quick_settings", "list_installed_apps", "open_app",
            "control_phone_alert", "show_notification", "show_toast",
            // Multimedia
            "search_stream", "get_stream_info", "play_stream_audio", "play_stream_video",
            "control_stream_playback", "media_playback_control", "media_volume_control",
            "get_media_status",
            // Communication
            "compose_email", "compose_text_message", "share_text", "find_email_contact",
            // Naira information
            "get_naira_info",
            // External plugins
            "get_live_cricket_scores", "get_cricket_matches", "get_cricket_scorecard",
            "search_wikipedia", "read_wikipedia_article",
            "live_weather_report",
            // Random
            "random_number", "random_boolean", "random_picture",
            // Terminal
            "shell_list", "shell_exec", "shell_job_list", "shell_job_get", "shell_job_wait",
            "shell_job_stop", "file_read", "file_write", "file_edit", "file_multi_edit",
            "file_glob", "file_grep",
        )
        val names = ToolRegistry.definitions.map { it.name }.toSet()

        expected.forEach { name ->
            assertTrue("'$name' must be registered as an independent tool.", name in names)
        }
        expected.forEach { name ->
            val tool = ToolRegistry.find(name) ?: error("$name missing")
            val properties = tool.parameters["properties"] as? JsonObject ?: error("$name has no properties")
            assertFalse("$name must not expose an action enum.", "action" in properties)
        }
    }

    @Test
    fun `custom tools are only exposed when their plugin is installed`() {
        val systemOnlyNames = ToolRegistry.definitionsForInstalledCustomPlugins(emptySet())
            .map { it.name }
            .toSet()
        val weatherInstalledNames = ToolRegistry.definitionsForInstalledCustomPlugins(setOf("weather"))
            .map { it.name }
            .toSet()
        val cricketInstalledNames = ToolRegistry.definitionsForInstalledCustomPlugins(setOf("cricket"))
            .map { it.name }
            .toSet()

        assertTrue("System tools stay available.", "get_current_time" in systemOnlyNames)
        assertFalse("Weather tools stay hidden until installed.", "live_weather_report" in systemOnlyNames)
        assertFalse("Cricket tools stay hidden until installed.", "get_live_cricket_scores" in systemOnlyNames)
        assertTrue("Installing Weather exposes its tool.", "live_weather_report" in weatherInstalledNames)
        assertFalse("Installing Weather does not expose Cricket.", "get_live_cricket_scores" in weatherInstalledNames)
        assertTrue("Installing Cricket exposes its tool.", "get_live_cricket_scores" in cricketInstalledNames)
        assertFalse("Installing Cricket does not expose Weather.", "live_weather_report" in cricketInstalledNames)
    }

    @Test
    fun `live weather report requires a location and replaces the old tool name`() {
        val tool = ToolRegistry.find("live_weather_report")
            ?: error("The live weather report must be registered.")
        val parameters = tool.parameters
        val properties = parameters.getValue("properties").jsonObject

        assertTrue(parameters.getValue("required").jsonArray.any {
            it.jsonPrimitive.content == "location"
        })
        assertEquals(
            "string",
            properties.getValue("location").jsonObject
                .getValue("type").jsonPrimitive.content,
        )
        assertNull(ToolRegistry.find("get_weather_report"))
    }

    @Test
    fun `all exposed tools have plain prose descriptions without removed sections`() {
        val removedSections = listOf(
            "**Purpose:**",
            "**Mandatory trigger:**",
            "**No guessing:**",
            "**Do not use (negative rule):**",
            "**Prerequisites:**",
        )
        val tools = ToolRegistry.definitions + AgentOrchestrator.toolDefinition()

        assertTrue(tools.isNotEmpty())
        tools.forEach { tool ->
            assertTrue("${tool.name} must have a description.", tool.description.isNotBlank())
            removedSections.forEach { section ->
                assertFalse(
                    "${tool.name} still uses the removed description section '$section'.",
                    tool.description.contains(section),
                )
            }
        }
    }

    @Test
    fun `all result limits declare integer parameters`() {
        val limits = ToolRegistry.definitions.mapNotNull { tool ->
            val properties = tool.parameters["properties"]?.jsonObject
            properties?.get("limit")?.let { tool.name to it.jsonObject }
        }

        assertTrue(limits.isNotEmpty())
        limits.forEach { (toolName, schema) ->
            assertEquals(
                "$toolName limit must be an integer.",
                "integer",
                schema.getValue("type").jsonPrimitive.content,
            )
            assertTrue(
                "$toolName limit needs a description.",
                schema.getValue("description").jsonPrimitive.content.isNotBlank(),
            )
        }
    }

    @Test
    fun `the live model is offered every registered tool`() {
        // Both pipelines declare concrete tools, so any dropped declaration is an uncallable action.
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

    @Test
    fun `plugin and parallel tools keep their metadata on the independent tools`() {
        assertTrue(ToolRegistry.isParallelizable("live_weather_report"))
        assertTrue(ToolRegistry.isParallelizable("get_live_cricket_scores"))
        assertTrue(ToolRegistry.isParallelizable("search_wikipedia"))
        assertFalse(ToolRegistry.isParallelizable("play_stream_audio"))
        assertFalse(ToolRegistry.isParallelizable("create_todo"))
        assertEquals("weather", ToolRegistry.customPluginForTool("live_weather_report"))
        assertEquals("cricket", ToolRegistry.customPluginForTool("get_live_cricket_scores"))
        assertNotNull(ToolRegistry.providerFor("read_screen"))
        assertNotNull(ToolRegistry.providerFor("get_live_cricket_scores"))
    }
}
