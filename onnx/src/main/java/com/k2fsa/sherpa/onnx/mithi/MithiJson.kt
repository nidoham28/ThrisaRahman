package com.k2fsa.sherpa.onnx.mithi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

internal object MithiJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject
}

internal fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int
internal fun JsonObject.long(key: String): Long = getValue(key).jsonPrimitive.long
internal fun JsonObject.double(key: String): Double = getValue(key).jsonPrimitive.double
internal fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject
internal fun JsonObject.arr(key: String): JsonArray = getValue(key).jsonArray

internal fun JsonObject.optInt(key: String, default: Int): Int =
    (this[key] as? JsonPrimitive)?.int ?: default

internal fun JsonObject.optLong(key: String, default: Long): Long =
    (this[key] as? JsonPrimitive)?.long ?: default

internal fun JsonObject.optDouble(key: String, default: Double): Double =
    (this[key] as? JsonPrimitive)?.double ?: default

internal fun JsonArray.strings(): List<String> = map { it.jsonPrimitive.content }
internal fun JsonArray.ints(): List<Int> = map { it.jsonPrimitive.int }
