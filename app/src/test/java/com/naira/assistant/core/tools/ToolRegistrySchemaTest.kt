package com.naira.assistant.core.tools

import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS
import com.naira.assistant.ai.AgentOrchestrator
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.naira.assistant.tool.util.ToolSearchEngine
import com.nidoham.terminal.TermuxCommandPolicy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            val parameters = tool.parameters.toKotlinxJsonObject()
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
    fun `Termux command schema allows risk-classified commands and package names`() {
        val termuxTool = ToolRegistry.find("termux_command")
            ?: error("The Termux command tool must be registered.")
        val termuxSchema = termuxTool.parameters
            .toKotlinxJsonObject()
        val properties = termuxSchema.getValue("properties").jsonObject
        val commandSchema = properties.getValue("command").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }
        val packageSchema = properties.getValue("package").jsonObject

        assertEquals("string", commandSchema.getValue("type").jsonPrimitive.content)
        assertFalse(commandSchema.containsKey("enum"))
        assertEquals(
            TermuxCommandPolicy.MAX_COMMAND_LENGTH,
            commandSchema.getValue("maxLength").jsonPrimitive.intOrNull,
        )
        assertEquals(
            listOf(
                "run_command",
                "write_text_file",
                "create_directory",
                "install_package",
                "remove_package",
                "get_package",
            ),
            actions,
        )
        assertFalse(packageSchema.containsKey("enum"))
        assertEquals(TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS, termuxTool.executionTimeoutMillis)
    }

    @Test
    fun `memory writes and mutations are grouped under the memory management tool`() {
        val names = ToolRegistry.definitions.map { it.name }.toSet()
        val memoryTool = ToolRegistry.find("memory_management")
            ?: error("Memory management must be registered.")
        val actionSchema = memoryTool.parameters.toKotlinxJsonObject()
            .getValue("properties").jsonObject
            .getValue("action").jsonObject

        assertTrue("memory_management" in names)
        assertTrue(
            actionSchema.getValue("enum").jsonArray.map { it.jsonPrimitive.content }
                .containsAll(listOf("read_memories", "insert_memories", "list_memories", "search_memories", "update_memories", "remove_memories", "merge_memories")),
        )
        assertFalse("insert_memory" in names)
        assertFalse("update_memory" in names)
        assertFalse("remove_memory" in names)
        assertFalse("search_memories" in names)
        assertFalse("list_memories" in names)
    }

    @Test
    fun `reminder and alarm actions are grouped under their management tools`() {
        val names = ToolRegistry.definitions.map { it.name }.toSet()
        val expectedActions = mapOf(
            "reminder_management" to setOf(
                "create_reminders",
                "read_reminders",
                "update_reminders",
                "delete_reminders",
                "list_reminders",
                "search_reminders",
                "snooze_reminders",
                "mark_reminders_done",
            ),
            "alarm_management" to setOf(
                "create_alarms",
                "read_alarms",
                "list_alarms",
                "update_alarms",
                "delete_alarms",
                "set_timers",
                "show_alarms",
            ),
        )

        expectedActions.forEach { (toolName, actions) ->
            val tool = ToolRegistry.find(toolName)
                ?: error("$toolName must be registered.")
            val actionNames = tool.parameters.toKotlinxJsonObject()
                .getValue("properties").jsonObject
                .getValue("action").jsonObject
                .getValue("enum").jsonArray
                .map { it.jsonPrimitive.content }

            assertEquals(actions, actionNames.toSet())
        }

        assertTrue("reminder_management" in names)
        assertTrue("alarm_management" in names)
        assertFalse("create_reminder" in names)
        assertFalse("get_alarm" in names)
        assertFalse("list_alarms" in names)
    }

    @Test
    fun `multimedia cricket and random actions are grouped under their management tools`() {
        val groupedActions = mapOf(
            "multimedia_management" to setOf(
                "search_stream",
                "get_stream_info",
                "play_stream_audio",
                "play_stream_video",
                "control_stream_playback",
                "media_playback_control",
                "media_volume_control",
                "get_media_status",
            ),
            "live_cricket_report" to setOf(
                "get_live_cricket_scores",
                "get_cricket_matches",
                "get_cricket_scorecard",
            ),
            "random_management" to setOf(
                "random_number",
                "random_boolean",
                "random_picture",
            ),
        )

        groupedActions.forEach { (toolName, expectedActions) ->
            val tool = ToolRegistry.find(toolName)
                ?: error("$toolName must be registered.")
            val actions = tool.parameters.toKotlinxJsonObject()
                .getValue("properties").jsonObject
                .getValue("action").jsonObject
                .getValue("enum").jsonArray
                .map { it.jsonPrimitive.content }

            assertEquals(expectedActions, actions.toSet())
        }

        assertNull(ToolRegistry.find("media_playback_control"))
        assertNull(ToolRegistry.find("media_volume_control"))
        assertNull(ToolRegistry.find("get_media_status"))
        assertNull(ToolRegistry.find("media_management"))
        assertNull(ToolRegistry.find("live_cricket_news"))
        assertNull(ToolRegistry.find("get_live_cricket_scores"))
        assertNull(ToolRegistry.find("get_cricket_matches"))
        assertNull(ToolRegistry.find("get_cricket_scorecard"))
        assertNull(ToolRegistry.find("random_number"))
        assertNull(ToolRegistry.find("random_boolean"))
        assertNull(ToolRegistry.find("random_picture"))
        assertTrue(ToolRegistry.isParallelizable("live_cricket_report"))
        assertFalse(ToolRegistry.isParallelizable("multimedia_management"))
        assertFalse(ToolRegistry.isParallelizable("random_management"))
    }

    @Test
    fun `terminal tools are not exposed to the assistant`() {
        assertNull(ToolRegistry.find("terminal_find_tool"))
        assertNull(ToolRegistry.find("terminal_calculate"))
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

        assertTrue("System tools stay available.", "device_management" in systemOnlyNames)
        assertFalse("Weather tools stay hidden until installed.", "live_weather_report" in systemOnlyNames)
        assertFalse("Cricket tools stay hidden until installed.", "live_cricket_report" in systemOnlyNames)
        assertTrue("Installing Weather exposes its tool.", "live_weather_report" in weatherInstalledNames)
        assertFalse("Installing Weather does not expose Cricket.", "live_cricket_report" in weatherInstalledNames)
        assertTrue("Installing Cricket exposes its tool.", "live_cricket_report" in cricketInstalledNames)
        assertFalse("Installing Cricket does not expose Weather.", "live_weather_report" in cricketInstalledNames)
    }

    @Test
    fun `live weather report requires a location and replaces the old tool name`() {
        val tool = ToolRegistry.find("live_weather_report")
            ?: error("The live weather report must be registered.")
        val parameters = tool.parameters.toKotlinxJsonObject()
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
            val properties = tool.parameters.toKotlinxJsonObject()["properties"]?.jsonObject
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
    fun `communication management groups actions and declares their arguments`() {
        val tool = ToolRegistry.definitions.single { it.name == "communicate_management" }
        val parameters = tool.parameters.toKotlinxJsonObject()
        val properties = parameters.getValue("properties").jsonObject
        val query = properties.getValue("query").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }

        assertEquals(
            setOf("compose_email", "compose_message", "share_text", "find_email_contact"),
            actions.toSet(),
        )
        assertTrue(query.getValue("type").jsonPrimitive.content == "string")
        assertTrue(properties.getValue("body").jsonObject
            .getValue("type").jsonPrimitive.content == "string")
        assertTrue(properties.getValue("phone_number").jsonObject
            .getValue("type").jsonPrimitive.content == "string")
        assertTrue(parameters.getValue("required").jsonArray.any { it.jsonPrimitive.content == "action" })
        assertNull(ToolRegistry.find("compose_email"))
        assertNull(ToolRegistry.find("compose_text_message"))
        assertNull(ToolRegistry.find("share_text"))
        assertNull(ToolRegistry.find("find_email_contact"))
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
    fun `stream actions are declared by multimedia management`() {
        val tool = ToolRegistry.find("multimedia_management")
            ?: error("multimedia_management must remain the sole multimedia tool.")
        val properties = tool.parameters.toKotlinxJsonObject()["properties"]?.jsonObject
            ?: error("multimedia_management must declare object properties.")
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }
            .toSet()

        assertTrue(
            actions.containsAll(
                setOf(
                    "search_stream",
                    "get_stream_info",
                    "play_stream_audio",
                    "play_stream_video",
                    "control_stream_playback",
                ),
            ),
        )
        assertTrue(properties.containsKey("query"))
        assertTrue(properties.containsKey("video"))
        assertFalse(ToolRegistry.isParallelizable("multimedia_management"))
        assertNull(ToolRegistry.find("search_stream"))
        assertNull(ToolRegistry.find("get_youtube_video_info"))
        assertNull(ToolRegistry.find("play_youtube_audio"))
        assertNull(ToolRegistry.find("play_youtube_video"))
        assertNull(ToolRegistry.find("control_audio_playback"))
    }

    @Test
    fun `wikipedia management declares bounded search and article inputs`() {
        val tool = ToolRegistry.find("wikipedia_management")
            ?: error("Wikipedia management must be registered.")
        val parameters = tool.parameters.toKotlinxJsonObject()
        val properties = parameters.getValue("properties").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }
            .toSet()

        assertEquals(setOf("search_wikipedia", "read_wikipedia_article"), actions)
        assertTrue(properties.containsKey("query"))
        assertTrue(properties.containsKey("title"))
        assertEquals(
            10,
            properties.getValue("limit").jsonObject
                .getValue("maximum").jsonPrimitive.intOrNull,
        )
        assertEquals(
            1_200,
            properties.getValue("max_chars").jsonObject
                .getValue("maximum").jsonPrimitive.intOrNull,
        )
        assertNull(ToolRegistry.find("search_wikipedia"))
        assertNull(ToolRegistry.find("read_wikipedia_article"))
    }

    @Test
    fun `stream search limit is bounded and defaults in range`() {
        val limit = ToolRegistry.find("multimedia_management")!!
            .parameters.toKotlinxJsonObject().getValue("properties").jsonObject
            .getValue("limit").jsonObject

        val minimum = limit.getValue("minimum").jsonPrimitive.intOrNull!!
        val maximum = limit.getValue("maximum").jsonPrimitive.intOrNull!!
        val default = limit.getValue("default").jsonPrimitive.intOrNull!!

        assertTrue("limit range must be sane.", minimum > 0 && minimum <= maximum)
        assertTrue("limit default must be inside its range.", default in minimum..maximum)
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
