package com.naira.assistant.util

import kotlin.collections.iterator
import kotlin.text.iterator

/**
 * A tiny, dependency-free JSON model.
 *
 * Every provider client, the profile store and the tool registry speak this type, which keeps the
 * shared module free of an extra serialization dependency and lets us add providers without
 * touching build configuration.
 */
sealed class JsonValue {

    /** Renders this value as compact JSON into [builder]. */
    abstract fun render(builder: StringBuilder)

    /** Renders this value as compact JSON. */
    fun stringify(): String = StringBuilder().also { render(it) }.toString()

    fun getValue(key: String): JsonValue =
        (this as? JsonObject)?.fields?.getValue(key) ?: JsonNull

    val jsonObject: JsonObject
        get() = this as? JsonObject ?: JsonObject(emptyMap())

    val jsonArray: JsonArray
        get() = this as? JsonArray ?: JsonArray(emptyList())

    val jsonPrimitive: JsonPrimitiveView
        get() = when (this) {
            is JsonString -> JsonPrimitiveView(value, true)
            is JsonNumber -> JsonPrimitiveView(stringify(), false)
            is JsonBool -> JsonPrimitiveView(value.toString(), false)
            is JsonNull -> JsonPrimitiveView("null", false)
            else -> JsonPrimitiveView("", false)
        }
}

/** JSON `null`. */
object JsonNull : JsonValue() {
    override fun render(builder: StringBuilder) {
        builder.append("null")
    }
}

/** JSON boolean. */
data class JsonBool(val value: Boolean) : JsonValue() {
    override fun render(builder: StringBuilder) {
        builder.append(if (value) "true" else "false")
    }
}

/** JSON number. Integral values are rendered without a fractional part. */
data class JsonNumber(val value: Double) : JsonValue() {
    override fun render(builder: StringBuilder) {
        if (!value.isFinite()) {
            builder.append("null")
            return
        }
        val rounded = value.toLong()
        val isIntegral = rounded.toDouble() == value && value > -9.0E15 && value < 9.0E15
        if (isIntegral) builder.append(rounded) else builder.append(value)
    }
}

/** JSON string. */
data class JsonString(val value: String) : JsonValue() {
    override fun render(builder: StringBuilder) {
        appendJsonString(builder, value)
    }
}

/** JSON array. */
data class JsonArray(val items: List<JsonValue>) : JsonValue(), List<JsonValue> by items {
    override fun render(builder: StringBuilder) {
        builder.append('[')
        items.forEachIndexed { index, item ->
            if (index > 0) builder.append(',')
            item.render(builder)
        }
        builder.append(']')
    }
}

/** JSON object. Iteration follows the insertion order of [fields]. */
data class JsonObject(val fields: Map<String, JsonValue>) : JsonValue(), Map<String, JsonValue> by fields {
    override fun render(builder: StringBuilder) {
        builder.append('{')
        var first = true
        for ((key, value) in fields) {
            if (!first) builder.append(',')
            first = false
            appendJsonString(builder, key)
            builder.append(':')
            value.render(builder)
        }
        builder.append('}')
    }
}

// ---------------------------------------------------------------------------------------------
// Builders
// ---------------------------------------------------------------------------------------------

/** Builds a [JsonObject], skipping entries whose value is `null`. */
fun jsonObject(vararg fields: Pair<String, JsonValue?>): JsonObject {
    val map = LinkedHashMap<String, JsonValue>(fields.size)
    for ((key, value) in fields) {
        if (value != null) map[key] = value
    }
    return JsonObject(map)
}

/** Builds a [JsonArray] from already encoded values. */
fun jsonArray(values: List<JsonValue>): JsonArray = JsonArray(values)

/** Builds a [JsonArray] of strings. */
fun jsonStrings(values: List<String>): JsonArray = JsonArray(values.map { JsonString(it) })

/** Encodes a nullable string, mapping `null` to [JsonNull]. */
fun jsonText(value: String?): JsonValue = value?.let { JsonString(it) } ?: JsonNull

/** Encodes an [Int] as JSON. */
fun jsonNumber(value: Int): JsonNumber = JsonNumber(value.toDouble())

/** Encodes a [Double] as JSON. */
fun jsonNumber(value: Double): JsonNumber = JsonNumber(value)

// ---------------------------------------------------------------------------------------------
// Read helpers. They are tolerant: a wrong shape yields `null` instead of throwing.
// ---------------------------------------------------------------------------------------------

/** Reads [name] from this value when it is a [JsonObject]. */
fun JsonValue?.field(name: String): JsonValue? = (this as? JsonObject)?.fields?.get(name)

/** Reads [position] from this value when it is a [JsonArray]. */
fun JsonValue?.index(position: Int): JsonValue? = (this as? JsonArray)?.items?.getOrNull(position)

/**
 * Walks a path of object keys and/or array indices.
 *
 * `response.path("choices", "0", "message", "content")`
 */
fun JsonValue?.path(vararg segments: String): JsonValue? {
    var current: JsonValue? = this
    for (segment in segments) {
        val container = current
        current = if (container is JsonArray) {
            val position = segment.toIntOrNull() ?: return null
            container.items.getOrNull(position)
        } else {
            container.field(segment)
        }
    }
    return current
}

/** Reads this value as a string, coercing numbers and booleans. */
fun JsonValue?.asStringOrNull(): String? = when (this) {
    is JsonString -> value
    is JsonNumber -> stringify()
    is JsonBool -> value.toString()
    else -> null
}

/** Reads this value as a double. */
fun JsonValue?.asNumberOrNull(): Double? = when (this) {
    is JsonNumber -> value
    is JsonString -> value.trim().toDoubleOrNull()
    else -> null
}

/** Reads this value as an int. */
fun JsonValue?.asIntOrNull(): Int? = asNumberOrNull()?.takeIf { it.isFinite() }?.toInt()

/** Reads this value as a boolean. */
fun JsonValue?.asBoolOrNull(): Boolean? = when (this) {
    is JsonBool -> value
    is JsonString -> value.lowercase().toBooleanStrictOrNull()
    else -> null
}

/** Reads this value as a list of values when it is an array. */
fun JsonValue?.asArrayOrNull(): List<JsonValue>? = (this as? JsonArray)?.items

/** Reads this value as a list of strings. */
fun JsonValue?.asStringList(): List<String> =
    asArrayOrNull().orEmpty().mapNotNull { it.asStringOrNull() }

/** Reads this value as a map of string to string. */
fun JsonValue?.asStringMap(): Map<String, String> =
    (this as? JsonObject)?.fields.orEmpty().mapNotNull { (key, value) ->
        value.asStringOrNull()?.let { key to it }
    }.toMap()

/** Kotlin-style object access used by tool definitions and tests. */
operator fun JsonValue?.get(key: String): JsonValue? =
    (this as? JsonObject)?.fields?.get(key)

fun JsonObject.getValue(key: String): JsonValue =
    fields.getValue(key)

fun JsonValue.getValue(key: String): JsonValue =
    (this as? JsonObject)?.fields?.getValue(key)
        ?: JsonNull

val JsonValue?.jsonObject: JsonObject
    get() = this as? JsonObject ?: JsonObject(emptyMap())

val JsonValue?.jsonArray: JsonArray
    get() = this as? JsonArray ?: JsonArray(emptyList())

data class JsonPrimitiveView(
    val content: String,
    val isString: Boolean,
) {
    val int: Int get() = content.toIntOrNull() ?: 0
}

val JsonValue?.jsonPrimitive: JsonPrimitiveView
    get() = when (this) {
        is JsonString -> JsonPrimitiveView(value, true)
        is JsonNumber -> JsonPrimitiveView(stringify(), false)
        is JsonBool -> JsonPrimitiveView(value.toString(), false)
        is JsonNull -> JsonPrimitiveView("null", false)
        else -> JsonPrimitiveView("", false)
    }

/**
 * Appends [value] as a quoted JSON string, escaping everything the spec requires.
 */
private fun appendJsonString(builder: StringBuilder, value: String) {
    builder.append('"')
    for (character in value) {
        when (character) {
            '"' -> builder.append("\\\"")
            '\\' -> builder.append("\\\\")
            '\n' -> builder.append("\\n")
            '\r' -> builder.append("\\r")
            '\t' -> builder.append("\\t")
            '\b' -> builder.append("\\b")
            '\u000C' -> builder.append("\\f")
            else -> {
                if (character < ' ') {
                    builder.append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    builder.append(character)
                }
            }
        }
    }
    builder.append('"')
}
