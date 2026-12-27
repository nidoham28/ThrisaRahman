package com.naira.assistant.domain.tool

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Provider-neutral result of one tool call, following Agora's provider contract.
 *
 * [text] is the model-facing output, [response] is the structured JSON envelope kept for the UI,
 * and [image] carries display pixels when a tool produces an image.
 */
@Serializable
data class ToolExecutionResult(
    val text: String,
    val response: JsonObject = JsonObject(emptyMap()),
    @Transient val image: ByteArray? = null,
    val imageMimeType: String = "image/jpeg",
    val isError: Boolean = false,
)

/**
 * Supplies tool definitions and executes tools by name.
 *
 * Each provider declares its tools with [ToolDefinition] / [ToolFunction] / [ToolParameters] /
 * [ToolProperty] and executes raw JSON arguments for the names it [handles].
 */
interface ToolProvider {
    /** Tool definitions this provider exposes. */
    fun definitions(): List<ToolDefinition>

    /** Executes one named tool call and returns its structured result. */
    suspend fun executeOneShotResult(name: String, arguments: String): ToolExecutionResult

    /** Executes one named tool call and returns the model-facing text. */
    suspend fun execute(name: String, arguments: String): String =
        executeOneShotResult(name, arguments).text

    /** Whether this provider can execute the given tool name. */
    fun handles(name: String): Boolean
}

/** Wire name of this tool. */
val ToolDefinition.name: String get() = function.name

/** Model-facing description of this tool. */
val ToolDefinition.description: String get() = function.description

/** JSON Schema object generated from [ToolFunction.parameters]. */
val ToolDefinition.parameters: JsonObject get() = function.parameters.toJsonSchema()

/** JSON Schema object generated from [ToolParameters]. */
fun ToolParameters.toJsonSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        properties.forEach { (name, property) ->
            put(name, property.toJsonSchema())
        }
    }
    if (required.isNotEmpty()) {
        put("required", JsonArray(required.map(::JsonPrimitive)))
    }
}

private const val ENUM_MARKER = "One of:"

/** Allowed values declared on this property, from its explicit enum or `One of: a, b, c.` description. */
fun ToolProperty.enumValues(): List<String>? {
    enum?.takeIf { it.isNotEmpty() }?.let { return it }
    val index = description.lastIndexOf(ENUM_MARKER)
    if (index < 0) return null
    val raw = description.substring(index + ENUM_MARKER.length).trim().trimEnd('.')
    if (raw.isEmpty()) return null
    return raw.split(',').map(String::trim).filter(String::isNotEmpty)
}

/** JSON Schema object generated from one [ToolProperty], including nested items and objects. */
fun ToolProperty.toJsonSchema(): JsonObject = buildJsonObject {
    put("type", type)
    if (description.isNotEmpty()) put("description", description)
    enumValues()?.let { values ->
        put("enum", JsonArray(values.map(::JsonPrimitive)))
    }
    items?.let { put("items", it.toJsonSchema()) }
    if (properties.isNotEmpty()) {
        putJsonObject("properties") {
            properties.forEach { (name, property) -> put(name, property.toJsonSchema()) }
        }
    }
    if (required.isNotEmpty()) {
        put("required", JsonArray(required.map(::JsonPrimitive)))
    }
}

/** Parses raw tool arguments, falling back to an empty object. */
fun parseToolArguments(arguments: String): JsonObject =
    runCatching {
        Json.parseToJsonElement(arguments.ifBlank { "{}" }) as? JsonObject
    }.getOrNull() ?: JsonObject(emptyMap())

/** Identity alias kept for callers that bridge both JSON models. */
fun JsonObject.toKotlinxJsonObject(): JsonObject = this
