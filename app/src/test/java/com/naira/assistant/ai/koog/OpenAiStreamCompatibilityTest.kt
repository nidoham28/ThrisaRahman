package com.naira.assistant.ai.koog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiStreamCompatibilityTest {

    @Test
    fun `fills missing required fields on streamed chunks`() {
        val normalized = OpenAiStreamChunkNormalizer.normalize(
            """{"choices":[{"delta":{"content":"hi"}}]}""",
        )
        val root = Json.parseToJsonElement(normalized) as JsonObject

        assertEquals("", root["model"]!!.jsonPrimitive.content)
        assertEquals(0L, root["created"]!!.jsonPrimitive.long)
        assertEquals("chatcmpl", root["id"]!!.jsonPrimitive.content)
        assertEquals("chat.completion.chunk", root["object"]!!.jsonPrimitive.content)
        val choice = root["choices"]!!.jsonArray.single().jsonObject
        assertEquals(0, choice["index"]!!.jsonPrimitive.content.toInt())
        assertEquals("hi", choice["delta"]!!.jsonObject["content"]!!.jsonPrimitive.content)
    }

    @Test
    fun `keeps existing fields and adds a delta when the choice has none`() {
        val normalized = OpenAiStreamChunkNormalizer.normalize(
            """{"id":"abc","created":12,"model":"m","choices":[{"index":1}]}""",
        )
        val root = Json.parseToJsonElement(normalized) as JsonObject

        assertEquals("abc", root["id"]!!.jsonPrimitive.content)
        assertEquals(12L, root["created"]!!.jsonPrimitive.long)
        assertEquals("m", root["model"]!!.jsonPrimitive.content)
        val choice = root["choices"]!!.jsonArray.single().jsonObject
        assertEquals(1, choice["index"]!!.jsonPrimitive.content.toInt())
        assertTrue(choice["delta"] is JsonObject)
    }

    @Test
    fun `passes through non-json data unchanged`() {
        assertEquals("not json", OpenAiStreamChunkNormalizer.normalize("not json"))
    }
}
