package com.naira.assistant.tool

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Shared JSON argument readers and action-argument shaping for tools and executors. */
internal object ToolJson {
    /**
     * Safely extracts a string argument from a tool call.
     *
     * Rejects null, numbers, booleans, arrays, and objects.
     */
    fun jsonStringArg(args: JsonObject, key: String): String? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.content.takeIf { it.isNotBlank() && it != "null" }
    }

    /**
     * Removes the outer `action` before calling a nested capability executor.
     * When [useOperation] is true, `operation` becomes the nested `action`.
     */
    fun actionArgs(args: JsonObject, useOperation: Boolean = false): JsonObject {
        val arguments = args.toMutableMap()
        arguments.remove("action")
        if (useOperation) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        }
        return JsonObject(arguments)
    }

    /** Shapes phone-control arguments for the underlying screen/alert executors. */
    fun phoneActionArgs(
        args: JsonObject,
        innerAction: String? = null,
        operationAsAction: Boolean = false,
        removeTapCount: Boolean = false,
    ): JsonObject {
        val arguments = args.toMutableMap()
        arguments.remove("action")
        if (operationAsAction) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        } else if (innerAction != null) {
            arguments["action"] = JsonPrimitive(innerAction)
        }
        if (removeTapCount) arguments.remove("tap_count")
        return JsonObject(arguments)
    }
}
