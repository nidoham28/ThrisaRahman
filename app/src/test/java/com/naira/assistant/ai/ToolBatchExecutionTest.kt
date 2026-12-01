package com.naira.assistant.ai

import com.naira.assistant.domain.FunctionCall
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolBatchExecutionTest {

    private val registered = setOf("get_current_time", "create_note")

    @Test
    fun `a throwing tool does not discard the other results in the batch`() = runBlocking {
        val batch = buildJsonArray {
            add(buildJsonObject {
                put("tool_name", "get_current_time")
                put("arguments", buildJsonObject {})
            })
            add(buildJsonObject {
                put("tool_name", "create_note")
                put("arguments", buildJsonObject { put("title", "Boom") })
            })
        }
        val executed = mutableListOf<String>()

        val results = batch.map { item ->
            executeBatchedTool(item, registered) { call ->
                executed += call.name
                if (call.name == "create_note") error("storage unavailable")
                AssistantToolResult(buildJsonObject { put("time", "09:00") })
            }
        }

        assertEquals(listOf("get_current_time", "create_note"), executed)
        assertEquals("09:00", results[0].getValue("time").jsonPrimitive.content)
        assertEquals("false", results[1].getValue("success").jsonPrimitive.content)
        assertTrue(
            results[1].getValue("error").jsonPrimitive.content.contains("storage unavailable"),
        )
    }

    @Test
    fun `unknown and malformed entries are reported without executing anything`() = runBlocking {
        var executed = false
        val execute: suspend (FunctionCall) -> AssistantToolResult = {
            executed = true
            AssistantToolResult(buildJsonObject {})
        }

        val unknown = executeBatchedTool(
            buildJsonObject {
                put("tool_name", "not_a_tool")
                put("arguments", buildJsonObject {})
            },
            registered,
            execute,
        )
        val malformed = executeBatchedTool(
            buildJsonObject { put("tool_name", "create_note") },
            registered,
            execute,
        )

        assertTrue(unknown.getValue("error").jsonPrimitive.content.contains("Unknown tool"))
        assertTrue(malformed.getValue("error").jsonPrimitive.content.contains("Invalid tool call"))
        assertEquals(false, executed)
    }

    @Test
    fun `a registered tool receives its exact arguments`() = runBlocking {
        var received: FunctionCall? = null

        val result = executeBatchedTool(
            buildJsonObject {
                put("tool_name", "create_note")
                put("arguments", buildJsonObject { put("title", "Buy milk") })
            },
            registered,
        ) { call ->
            received = call
            AssistantToolResult(buildJsonObject { put("ok", "true") })
        }

        assertEquals("create_note", received?.name)
        assertEquals("Buy milk", received?.args?.getValue("title")?.jsonPrimitive?.content)
        assertEquals("true", result.jsonObject.getValue("ok").jsonPrimitive.content)
    }
}
