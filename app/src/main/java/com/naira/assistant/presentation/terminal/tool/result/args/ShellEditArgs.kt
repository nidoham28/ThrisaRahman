package com.naira.assistant.presentation.terminal.tool.result.args

import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Decodes file_edit and file_multi_edit arguments into [ShellFileEdit] batches. */
internal object ShellEditArgs {

    /**
     * file_edit: exactly one replacement from old_string / new_string / replace_all. `edits` is not
     * part of this tool; a batch sent here is rejected with a pointer to file_multi_edit instead of
     * being half-applied.
     */
    fun single(args: Map<String, JsonElement>): Result<List<ShellFileEdit>> = runCatching {
        require(editsArray(args) == null) { "file_edit takes a single replacement; use file_multi_edit for edits" }
        val oldString = ShellArgs.string(args, "old_string")
        require(oldString.isNotEmpty()) { "old_string is required" }
        val newString = ShellArgs.stringOrNull(args, "new_string")
        require(newString != null) { "new_string is required" }
        listOf(ShellFileEdit(oldString, newString, ShellArgs.bool(args, "replace_all")))
    }

    /**
     * file_multi_edit: only the `edits` array (also accepted as a JSON-encoded string, which some models
     * send). Top-level old_string / new_string / replace_all are not part of this tool's schema and are
     * ignored, so placeholder values a model adds there can never conflict with the batch.
     */
    fun batch(args: Map<String, JsonElement>): Result<List<ShellFileEdit>> = runCatching {
        val edits = editsArray(args) ?: throw IllegalArgumentException("edits is required")
        require(edits.isNotEmpty()) { "edits must not be empty" }
        require(edits.size <= ShellLimits.EDIT_MAX_OPERATIONS) {
            "edits exceeds ${ShellLimits.EDIT_MAX_OPERATIONS} operations"
        }
        edits.mapIndexed { index, element ->
            val item = element as? JsonObject
                ?: throw IllegalArgumentException("edits[$index] must be an object")
            val oldString = (item["old_string"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
            require(oldString.isNotEmpty()) { "edits[$index]: old_string is required" }
            val newString = (item["new_string"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: throw IllegalArgumentException("edits[$index]: new_string is required")
            ShellFileEdit(
                oldString = oldString,
                newString = newString,
                replaceAll = (item["replace_all"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() == true,
            )
        }
    }

    /** The `edits` argument as an array, or null when absent, null or a blank string. */
    fun editsArray(args: Map<String, JsonElement>): JsonArray? = when (val raw = args["edits"]) {
        null, JsonNull -> null
        is JsonArray -> raw
        is JsonPrimitive -> if (raw.isString && raw.content.isNotBlank()) {
            runCatching { Json.parseToJsonElement(raw.content) as? JsonArray }.getOrNull()
                ?: throw IllegalArgumentException("edits must be an array")
        } else {
            null
        }
        else -> throw IllegalArgumentException("edits must be an array")
    }

}
