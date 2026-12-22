package com.naira.assistant.core.tools

import com.naira.assistant.tool.ToolExecutor
import com.naira.assistant.tool.domain.toolBlueprint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolExecutorTest {
    @Serializable
    private data class SampleArgs(
        val name: String,
        val count: Int? = null,
    )

    private val definition = toolBlueprint<SampleArgs>("sample", "sample")

    @Test
    fun `validates missing required and incompatible types`() {
        assertEquals("Missing required argument 'name'.", ToolExecutor.validate(definition, buildJsonObject {}))
        assertEquals("Argument 'count' must be integer.", ToolExecutor.validate(definition, buildJsonObject {
            put("name", "x")
            put("count", "many")
        }))
        assertNull(ToolExecutor.validate(definition, buildJsonObject { put("name", "x"); put("count", 2) }))
    }
}
