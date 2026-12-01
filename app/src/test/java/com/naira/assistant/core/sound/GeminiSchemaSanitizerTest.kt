package com.naira.assistant.core.sound

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSchemaSanitizerTest {

    private fun schema(raw: String): JsonObject =
        Json.parseToJsonElement(raw).jsonObject

    @Test
    fun `unsupported keywords are removed`() {
        val sanitized = GeminiSchemaSanitizer.sanitize(
            schema(
                """
                {"type":"object","additionalProperties":false,"${'$'}schema":"x",
                 "properties":{"name":{"type":"string","format":"date","enum":["a"]}}}
                """.trimIndent(),
            ),
        )

        assertFalse(sanitized.containsKey("additionalProperties"))
        assertFalse(sanitized.containsKey("\$schema"))
        val name = sanitized.getValue("properties").jsonObject.getValue("name").jsonObject
        assertFalse(name.containsKey("format"))
        assertFalse(name.containsKey("enum"))
        assertEquals("string", name.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun `supported keywords and required lists survive`() {
        val sanitized = GeminiSchemaSanitizer.sanitize(
            schema(
                """
                {"type":"object","properties":{"hour":{"type":"integer","minimum":0,"maximum":23}},
                 "required":["hour"]}
                """.trimIndent(),
            ),
        )

        assertTrue(sanitized.containsKey("required"))
        val hour = sanitized.getValue("properties").jsonObject.getValue("hour").jsonObject
        assertEquals("0", hour.getValue("minimum").jsonPrimitive.content)
        assertEquals("23", hour.getValue("maximum").jsonPrimitive.content)
    }

    @Test
    fun `nested arrays are sanitized recursively`() {
        val sanitized = GeminiSchemaSanitizer.sanitize(
            schema(
                """
                {"type":"object","properties":{"items":{"type":"array","uniqueItems":true,
                 "items":{"type":"object","properties":{"id":{"type":"string","title":"Id"}}}}}}
                """.trimIndent(),
            ),
        )
        val items = sanitized.getValue("properties").jsonObject.getValue("items").jsonObject

        assertFalse(items.containsKey("uniqueItems"))
        val id = items.getValue("items").jsonObject
            .getValue("properties").jsonObject.getValue("id").jsonObject
        assertFalse(id.containsKey("title"))
        assertEquals("string", id.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun `uppercase types are normalised to lowercase`() {
        val sanitized = GeminiSchemaSanitizer.sanitize(schema("""{"type":"OBJECT"}"""))

        assertEquals("object", sanitized.getValue("type").jsonPrimitive.content)
    }
}
