package com.naira.assistant.core.tools

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.domain.tool.name
import com.naira.assistant.tool.util.ToolSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSearchEngineTest {

    private fun tool(
        name: String,
        description: String,
        argumentName: String = "query",
    ): ToolDefinition = ToolDefinition(
        function = ToolFunction(
            name = name,
            description = description,
            parameters = ToolParameters(
                properties = mapOf(argumentName to ToolProperty("string", "argument")),
                required = listOf(argumentName),
            ),
        ),
    )

    @Test
    fun `keyword ranking prioritizes relevant tools and respects topK`() {
        val engine = ToolSearchEngine(
            listOf(
                tool("create_calendar_event", "Create a calendar appointment"),
                tool("create_note", "Save a note"),
                tool("set_timer", "Start a countdown timer"),
            )
        )

        val results = engine.search("create calendar appointment", topK = 1)

        assertEquals("create_calendar_event", results.single().name)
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
