package com.naira.assistant.core.sound

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reduces an app tool schema to the JSON Schema subset Gemini accepts.
 *
 * The text provider path strips unsupported keywords inside the `ai` module, but a Live
 * session is configured by this module, so the same rule set has to exist here:
 * `additionalProperties`, `format`, `enum`, `uniqueItems`, `const` and the exclusive
 * bounds are rejected by Gemini, and an unsupported keyword in one nested property
 * fails the entire session setup.
 *
 * Everything is structural and side-effect free, so the behaviour is unit testable.
 */
internal object GeminiSchemaSanitizer {

    /** Keywords Gemini rejects; keeping any of them fails the request. */
    private val UNSUPPORTED_KEYWORDS = setOf(
        "const",
        "exclusiveMaximum",
        "exclusiveMinimum",
        "format",
        "additionalProperties",
        "propertyNames",
        "enum",
        "uniqueItems",
        "\$schema",
        "\$id",
        "\$comment",
        "definitions",
        "\$defs",
        "examples",
    )

    /** Annotation keywords are dropped: they add setup size without guiding the model. */
    private val ANNOTATION_KEYWORDS = setOf(
        "title",
        "example",
        "examples",
        "deprecated",
    )

    fun sanitize(schema: JsonObject): JsonObject = sanitizeObject(schema)

    private fun sanitizeObject(schema: JsonObject): JsonObject {
        val result = LinkedHashMap<String, JsonElement>(schema.size)
        for ((key, value) in schema) {
            if (key in UNSUPPORTED_KEYWORDS || key in ANNOTATION_KEYWORDS) continue
            result[key] = sanitizeValue(key, value)
        }
        return JsonObject(result)
    }
    private fun sanitizeValue(key: String, value: JsonElement): JsonElement = when (value) {
        is JsonObject -> sanitizeObject(value)
        is JsonArray -> JsonArray(value.map { element -> sanitizeValue(key, element) })
        is JsonPrimitive -> {
            // Gemini only understands lowercase JSON schema types.
            if (key == "type" && value.isString) {
                JsonPrimitive(value.content.lowercase())
            } else {
                value
            }
        }
    }
}
