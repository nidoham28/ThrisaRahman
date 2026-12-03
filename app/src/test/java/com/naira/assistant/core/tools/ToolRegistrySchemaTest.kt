package com.naira.assistant.core.tools

import com.naira.assistant.ai.AgentOrchestrator
import com.naira.assistant.ai.coreToolDefinitions
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRegistrySchemaTest {

    @Test
    fun `all required arguments exist in registered tool schemas`() {
        val tools = ToolRegistry.definitions

        assertTrue(tools.isNotEmpty())
        assertTrue(tools.map { it.name }.toSet().size == tools.size)

        tools.forEach { tool ->
            val properties = tool.parameters["properties"] as? JsonObject
                ?: error("${tool.name} must declare object properties.")
            val required = tool.parameters["required"]?.jsonArray.orEmpty()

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
    fun `custom tools are only exposed when their plugin is installed`() {
        val systemOnlyNames = ToolRegistry.definitionsForInstalledCustomPlugins(emptySet())
            .map { it.name }
            .toSet()
        val weatherInstalledNames = ToolRegistry.definitionsForInstalledCustomPlugins(setOf("weather"))
            .map { it.name }
            .toSet()

        assertTrue("System tools stay available.", "control_flashlight" in systemOnlyNames)
        assertFalse("Weather tools stay hidden until installed.", "get_weather_report" in systemOnlyNames)
        assertFalse("Cricket tools stay hidden until installed.", "get_live_cricket_scores" in systemOnlyNames)
        assertTrue("Installing Weather exposes its tool.", "get_weather_report" in weatherInstalledNames)
        assertFalse("Installing Weather does not expose Cricket.", "get_live_cricket_scores" in weatherInstalledNames)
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
            val properties = tool.parameters["properties"]?.jsonObject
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
    fun `email lookup tool accepts a required query`() {
        val tool = ToolRegistry.definitions.single { it.name == "find_email_contact" }
        val properties = tool.parameters.getValue("properties").jsonObject
        val query = properties.getValue("query").jsonObject

        assertTrue(query.getValue("type").jsonPrimitive.content == "string")
        assertTrue(tool.parameters.getValue("required").jsonArray.any {
            it.jsonPrimitive.content == "query"
        })
    }

    @Test
    fun `terminal calculator accepts arbitrary variable names`() {
        val tool = ToolRegistry.definitions.single { it.name == "terminal_calculate" }
        val variables = tool.parameters.getValue("properties").jsonObject
            .getValue("variables").jsonObject

        assertTrue(variables.getValue("type").jsonPrimitive.content == "object")
        assertTrue(variables.getValue("additionalProperties").jsonObject
            .getValue("type").jsonPrimitive.content == "integer")
    }

    @Test
    fun `tool selection is never capped`() {
        // Discovery must be able to surface every tool, so its count argument has a floor but
        // no ceiling. A `maximum` here would reintroduce a cap on which tools the model can see.
        val topK = coreToolDefinitions()
            .single { it.name == "discover_tools" }
            .parameters.getValue("properties").jsonObject
            .getValue("top_k").jsonObject

        assertTrue(topK.containsKey("minimum"))
        assertTrue(
            "discover_tools top_k must not be capped.",
            !topK.containsKey("maximum"),
        )
    }

    @Test
    fun `the live model is offered every registered tool`() {
        // Independent of the text pipeline's discovery indirection: a live session declares
        // concrete tools, so any dropped declaration is an uncallable action.
        val declared = com.naira.assistant.core.sound.VoiceSessionFactory
            .liveFunctionDeclarations(ToolRegistry.definitions)
            .map { it.name }
            .toSet()

        assertEquals(ToolRegistry.definitions.map { it.name }.toSet(), declared)
    }

    @Test
    fun `youtube tools are registered and declare their arguments`() {
        val youtubeTools = setOf(
            "search_youtube",
            "get_youtube_video_info",
            "play_youtube_audio",
            "play_youtube_video",
            "control_audio_playback",
        )

        youtubeTools.forEach { name ->
            val tool = ToolRegistry.find(name)
                ?: error("Tool '$name' is not registered, so the model can never call it.")
            assertTrue(
                "$name must declare object properties.",
                tool.parameters["properties"] is JsonObject,
            )
        }

        // search_youtube is useful in parallel (read-only, independent queries).
        assertTrue(
            ToolRegistry.find("search_youtube")!!.parallelizable,
        )
        // Playback mutates device state and must never run concurrently.
        assertFalse(ToolRegistry.find("play_youtube_audio")!!.parallelizable)
        assertFalse(ToolRegistry.find("play_youtube_video")!!.parallelizable)
    }

    @Test
    fun `wikipedia tools are registered with bounded search and article inputs`() {
        val search = ToolRegistry.find("search_wikipedia")
            ?: error("Wikipedia search must be registered.")
        val read = ToolRegistry.find("read_wikipedia_article")
            ?: error("Wikipedia article reading must be registered.")
        val searchProperties = search.parameters.getValue("properties").jsonObject
        val readProperties = read.parameters.getValue("properties").jsonObject

        assertTrue(search.parameters.getValue("required").jsonArray.any {
            it.jsonPrimitive.content == "query"
        })
        assertTrue(read.parameters.getValue("required").jsonArray.any {
            it.jsonPrimitive.content == "title"
        })
        assertEquals(
            10,
            searchProperties.getValue("limit").jsonObject
                .getValue("maximum").jsonPrimitive.intOrNull,
        )
        assertEquals(
            1_200,
            readProperties.getValue("max_chars").jsonObject
                .getValue("maximum").jsonPrimitive.intOrNull,
        )
        assertTrue(search.description.contains("read_wikipedia_article"))
        assertTrue(read.description.contains("search_wikipedia"))
    }

    @Test
    fun `audio and video playback are distinct tools with distinct guidance`() {
        val audio = ToolRegistry.find("play_youtube_audio")!!
        val video = ToolRegistry.find("play_youtube_video")!!

        // Each must steer the model away from the other, or the model cannot
        // reliably choose between "listen" and "watch".
        assertTrue(audio.description.contains("play_youtube_video"))
        assertTrue(video.description.contains("play_youtube_audio"))
    }

    @Test
    fun `play_youtube_audio accepts a video or a query but does not require both`() {
        val tool = ToolRegistry.find("play_youtube_audio")!!
        val properties = tool.parameters.getValue("properties").jsonObject

        assertTrue(properties.containsKey("video"))
        assertTrue(properties.containsKey("query"))
        // Either source is valid; forcing both would make one of them a lie.
        assertTrue(tool.parameters.getValue("required").jsonArray.isEmpty())
    }

    @Test
    fun `audio playback tool only exposes documented actions`() {
        val tool = ToolRegistry.find("control_audio_playback")!!
        val actions = tool.parameters.getValue("properties").jsonObject
            .getValue("action").jsonObject
            .getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }
            .toSet()

        assertEquals(setOf("status", "pause", "resume", "stop"), actions)
    }

    @Test
    fun `youtube search limit is bounded and defaults in range`() {
        val limit = ToolRegistry.find("search_youtube")!!
            .parameters.getValue("properties").jsonObject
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
