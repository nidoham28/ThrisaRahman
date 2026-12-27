package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolExecutionResult
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

/** One result-shaping contract shared by every [ToolManagement] and [ToolManager]. */
internal object ToolResults {
    fun fromJson(
        response: JsonObject,
        image: ByteArray? = null,
        imageMimeType: String = "image/jpeg",
    ): ToolExecutionResult = ToolExecutionResult(
        text = response.toString(),
        response = response,
        image = image,
        imageMimeType = imageMimeType,
    )

    /** Wraps a management handler's string result in the app's JSON envelope. */
    fun management(result: String): ToolExecutionResult = fromJson(managementEnvelope(result))

    /**
     * Decodes typed arguments for one management action and wraps its string result.
     *
     * Decode failures become a model-readable error envelope; execution exceptions propagate to
     * the caller so cancellation and timeout handling stay in one place.
     */
    suspend fun <T> managementCall(
        name: String,
        args: JsonObject,
        deserializer: DeserializationStrategy<T>,
        execute: suspend (T) -> String,
    ): ToolExecutionResult {
        val decoded = try {
            managementJson.decodeFromJsonElement(deserializer, args)
        } catch (error: Exception) {
            return management("Error: Invalid arguments for '$name': ${error.message}")
        }
        return management(execute(decoded))
    }

    fun invalidArguments(name: String, error: Exception): ToolExecutionResult =
        management("Error: Invalid arguments for '$name': ${error.message}")

    private val managementJson = Json { ignoreUnknownKeys = true }

    /** A rejected call: validation, availability, approval, or an unknown tool. */
    fun error(message: String): ToolExecutionResult {
        val body = buildJsonObject { put("error", message) }
        return ToolExecutionResult(text = body.toString(), response = body, isError = true)
    }

    /** A throwable from a tool handler, reported in the structured failure envelope. */
    fun failure(name: String, exception: Exception): ToolExecutionResult =
        fromJson(failureJson(name, exception))

    fun failureJson(name: String, exception: Exception): JsonObject = buildJsonObject {
        put("success", false)
        put(
            "error",
            "Tool '$name' failed: " +
                (
                    exception.message
                        ?.takeIf { it.isNotBlank() }
                        ?: exception::class.simpleName.orEmpty()
                    ),
        )
    }

    fun timeout(name: String): ToolExecutionResult = fromJson(
        buildJsonObject {
            put("success", false)
            put("error", "Tool '$name' timed out. Try a narrower request.")
        },
    )

    private fun managementEnvelope(result: String): JsonObject {
        val structured = if (result.trimStart().startsWith("{")) {
            Json.parseToJsonElement(result) as? JsonObject
        } else {
            null
        }
        if (structured?.get("success")?.let { (it as? JsonPrimitive)?.booleanOrNull } != null) {
            return structured
        }
        return if (result.startsWith("Error:")) {
            buildJsonObject {
                put("success", false)
                put("error", result.removePrefix("Error:").trim())
            }
        } else {
            buildJsonObject {
                put("success", true)
                put("result", result)
            }
        }
    }
}
