package com.naira.assistant.tool

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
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

    /** Raw string argument, including blank text; null when absent, null or not a string. */
    fun stringValue(args: JsonObject, key: String): String? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || !primitive.isString) return null
        return primitive.content
    }

    /** Integer argument; null when absent, null, not a number or fractional. */
    fun intValue(args: JsonObject, key: String): Int? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || primitive.isString) return null
        return primitive.content.toLongOrNull()
            ?.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }
            ?.toInt()
    }

    /** Long argument; null when absent, null, not a number or fractional. */
    fun longValue(args: JsonObject, key: String): Long? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || primitive.isString) return null
        return primitive.content.toLongOrNull() ?: primitive.content.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it % 1.0 == 0.0 && it >= Long.MIN_VALUE && it < Long.MAX_VALUE }
            ?.toLong()
    }

    /** Boolean argument; null when absent, null or not a boolean. */
    fun boolValue(args: JsonObject, key: String): Boolean? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || primitive.isString) return null
        return primitive.content.toBooleanStrictOrNull()
    }

    /** Array of strings; null when absent, null or containing a non-string item. */
    fun stringListValue(args: JsonObject, key: String): List<String>? {
        val array = args[key] as? JsonArray ?: return null
        return array.map { element ->
            val primitive = element as? JsonPrimitive ?: return null
            if (primitive is JsonNull || !primitive.isString) return null
            primitive.content
        }
    }

    /** Array of integers; null when absent, null or containing a non-integer item. */
    fun intListValue(args: JsonObject, key: String): List<Int>? {
        val array = args[key] as? JsonArray ?: return null
        return array.map { element ->
            val primitive = element as? JsonPrimitive ?: return null
            if (primitive is JsonNull || primitive.isString) return null
            primitive.content.toLongOrNull()
                ?.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }
                ?.toInt() ?: return null
        }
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

    /** Copies [args] with a fixed inner [action] for an executor that still routes on it. */
    fun withAction(args: JsonObject, action: String): JsonObject =
        JsonObject(args.toMutableMap().apply { put("action", JsonPrimitive(action)) })
}
