package com.naira.assistant.tool.domain

import com.naira.assistant.util.JsonValue
import com.naira.assistant.util.JsonBool
import com.naira.assistant.util.JsonNumber
import com.naira.assistant.util.JsonString
import com.naira.assistant.util.JsonArray
import com.naira.assistant.util.JsonNull
import com.naira.assistant.util.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject as KtJsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray as KtJsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Builds the canonical [ToolSpec] from a legacy Kotlinx JSON parameter schema. */
fun toolSpec(
    name: String,
    description: String,
    parameters: KtJsonObject,
    executionTimeoutMillis: Long? = null,
): ToolSpec = ToolSpec(
    name = name,
    description = description,
    parameters = parameters.toCustomJsonObject(),
    executionTimeoutMillis = executionTimeoutMillis,
)

fun JsonValue.toKotlinxJsonObject(): KtJsonObject =
    Json.parseToJsonElement(stringify()) as KtJsonObject

fun kotlinx.serialization.json.JsonElement.toCustomJsonValue(): JsonValue = when (this) {
    is kotlinx.serialization.json.JsonNull -> JsonNull
    is JsonPrimitive -> when {
        isString -> JsonString(content)
        booleanOrNull != null -> JsonBool(booleanOrNull!!)
        doubleOrNull != null -> JsonNumber(doubleOrNull!!)
        else -> JsonString(content)
    }
    is KtJsonArray -> JsonArray(map { it.toCustomJsonValue() })
    is KtJsonObject -> JsonObject(this.mapValues { it.value.toCustomJsonValue() })
}

fun kotlinx.serialization.json.JsonObject.toCustomJsonObject(): JsonObject =
    toCustomJsonValue() as JsonObject
