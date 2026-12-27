package com.naira.assistant.core.tools

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolArgumentValidator
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolExecutorTest {

    private val definition = ToolDefinition(
        function = ToolFunction(
            name = "sample",
            description = "sample",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "Name"),
                    "count" to ToolProperty("integer", "Count"),
                ),
                required = listOf("name"),
            ),
        ),
    )

    @Test
    fun `validates missing required and incompatible types`() {
        assertEquals("Missing required argument 'name'.", ToolArgumentValidator.validate(definition, buildJsonObject {}))
        assertEquals("Argument 'count' must be integer.", ToolArgumentValidator.validate(definition, buildJsonObject {
            put("name", "x")
            put("count", "many")
        }))
        assertNull(ToolArgumentValidator.validate(definition, buildJsonObject { put("name", "x"); put("count", 2) }))
    }
}
