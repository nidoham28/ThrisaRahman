package com.naira.assistant.presentation.terminal.tool.result.args

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** Reads the decoded arguments of one terminal tool call; absent, null and non-primitive values are never mistaken for an empty string. */
internal object ShellArgs {

    fun parse(arguments: String): Map<String, JsonElement> {
        return try {
            val argsStr = arguments.ifBlank { "{}" }
            Json.decodeFromString<Map<String, JsonElement>>(argsStr)
        } catch (_: Exception) { emptyMap() }
    }

    /** String value of [key]; missing, non-primitive and JSON null all read as "" (not "null"). */
    fun string(args: Map<String, JsonElement>, key: String): String {
        val value = args[key]
        if (value == null || value is JsonNull) return ""
        return (value as? JsonPrimitive)?.content ?: ""
    }

    /** Like [string], but returns null when the key is missing, the value is JSON null, or the value is
     *  a non-primitive, so callers can tell "not provided" apart from an explicit empty string. */
    fun stringOrNull(args: Map<String, JsonElement>, key: String): String? {
        val value = args[key] ?: return null
        if (value is JsonNull) return null
        return (value as? JsonPrimitive)?.content
    }

    fun bool(args: Map<String, JsonElement>, key: String): Boolean =
        (args[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() == true

}
