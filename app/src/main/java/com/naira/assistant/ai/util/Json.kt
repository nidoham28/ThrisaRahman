package com.naira.assistant.ai.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@PublishedApi
internal val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

internal data class CustomBody(
    val key: String,
    val value: JsonElement,
)

internal fun JsonObject.mergeCustomBody(bodies: List<CustomBody>): JsonObject {
    if (bodies.isEmpty()) return this

    val content = toMutableMap()
    bodies.forEach { body ->
        if (body.key.isNotBlank()) {
            val existingValue = content[body.key]
            content[body.key] = if (existingValue is JsonObject && body.value is JsonObject) {
                mergeJsonObjects(existingValue, body.value)
            } else {
                body.value
            }
        }
    }
    return JsonObject(content)
}

private fun mergeJsonObjects(base: JsonObject, overlay: JsonObject): JsonObject {
    val result = base.toMutableMap()
    overlay.forEach { (key, value) ->
        val existingValue = result[key]
        result[key] = if (existingValue is JsonObject && value is JsonObject) {
            mergeJsonObjects(existingValue, value)
        } else {
            value
        }
    }
    return JsonObject(result)
}
