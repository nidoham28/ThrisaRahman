package com.naira.assistant.core.tools

import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.util.ToolSearchEngine
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSearchEngineTest {
    @Serializable
    private data class QueryArgs(val query: String)

    @Serializable
    private data class TimezoneArgs(val timezone: String)

    private fun tool(
        name: String,
        description: String,
        argumentName: String = "query",
    ): ToolBlueprint = if (argumentName == "timezone") {
        toolBlueprint<TimezoneArgs>(name = name, description = description)
    } else {
        toolBlueprint<QueryArgs>(name = name, description = description)
    }

    @Test
    fun `keyword ranking prioritizes relevant tools and respects topK`() {
        val engine = ToolSearchEngine(
            listOf(
                tool("calendar_management", "Create a calendar appointment"),
                tool("notes_management", "Search, create, update, and delete saved notes"),
                tool("set_timer", "Start a countdown timer"),
            )
        )

        val results = engine.search("create calendar appointment", topK = 1)

        assertEquals("calendar_management", results.single().name)
    }

    @Test
    fun `parameter names contribute to keyword ranking`() {
        val engine = ToolSearchEngine(
            listOf(
                tool("alpha", "unrelated", argumentName = "timezone"),
                tool("beta", "also unrelated", argumentName = "query"),
            )
        )

        assertTrue(engine.search("timezone", 1).single().name == "alpha")
    }
}
