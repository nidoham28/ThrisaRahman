package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.NotesStore
import com.naira.assistant.util.asArrayOrNull
import com.naira.assistant.util.asBoolOrNull
import com.naira.assistant.util.asNumberOrNull
import com.naira.assistant.util.asStringList
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

const val NOTES_MANAGEMENT_TOOL_NAME = "notes_management"

fun createNotesTool(store: NotesStore): Tool = buildNotesTool(store)

fun notesManagementToolSpec(): ToolSpec = buildNotesTool(null).let { tool ->
    ToolSpec(
        name = tool.name,
        description = tool.description,
        parameters = tool.parametersSchema,
    )
}

private fun buildNotesTool(store: NotesStore?): Tool = actionTool(
    name = NOTES_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Creates, reads, updates, searches, lists, and deletes saved user notes.
        **Mandatory trigger:** Use for notes that the user asked to save, find, edit, list, or remove.
        **No guessing:** Use exact IDs from note results; do not infer which note to change.
        **Do not use (negative rule):** Do not store or delete a note unless the action matches the user's intent.
        **Prerequisites:** Use action `create_notes`, `read_notes`, `update_notes`, `delete_notes`, `list_notes`, or `search_notes`; confirm destructive actions are explicitly requested.
    """.trimIndent(),
) {
    action(
        name = "read_notes",
        description = "Reads one saved note by its numeric ID.",
        "id" to ToolSchema.integer("Existing note ID."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive note ID."
        store?.read(id) ?: "Error: Note storage is unavailable."
    }

    action(
        name = "create_notes",
        description = "Creates a saved note.",
        "title" to ToolSchema.string("Concise note title.", values = emptyList()),
        "content" to ToolSchema.string("Note body."),
        "tags" to ToolSchema.array(ToolSchema.string("Short note tag.")),
        "pinned" to ToolSchema.boolean("Whether the note is pinned."),
        "color" to ToolSchema.string("Optional note color label."),
        required = listOf("title"),
    ) { args ->
        val title = args.field("title").asStringOrNull()?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'title' is required."
        if (title.length > 200) return@action "Error: 'title' cannot exceed 200 characters."
        val content = args.field("content").asStringOrNull()?.takeIf(String::isNotEmpty) ?: ""
        if (content.length > 50_000) return@action "Error: 'content' cannot exceed 50000 characters."
        val rawTags = args.field("tags")
        val tags = if (rawTags == null) emptyList() else rawTags.asValidatedTags()
            ?: return@action "Error: 'tags' must be an array of up to 20 non-empty strings."
        val rawPinned = args.field("pinned")
        val pinned = if (rawPinned == null) {
            false
        } else {
            rawPinned.asBoolOrNull()
                ?: return@action "Error: 'pinned' must be a boolean."
        }
        val color = args.field("color").asStringOrNull()?.trim() ?: ""
        if (color.length > 50) return@action "Error: 'color' cannot exceed 50 characters."
        store?.create(title, content, tags, pinned, color)
            ?: "Error: Note storage is unavailable."
    }

    action(
        name = "update_notes",
        description = "Updates an existing note; provide only fields that should change.",
        "id" to ToolSchema.integer("Existing note ID."),
        "title" to ToolSchema.string("Replacement title."),
        "content" to ToolSchema.string("Replacement body."),
        "tags" to ToolSchema.array(ToolSchema.string("Replacement tag.")),
        "pinned" to ToolSchema.boolean("Whether the note is pinned."),
        "color" to ToolSchema.string("Replacement note color label."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive note ID."
        val rawTitle = args.field("title")
        val title = rawTitle?.asStringOrNull()?.trim()
        if (rawTitle != null && (title == null || title.isBlank() || title.length > 200)) {
            return@action "Error: 'title' must be a non-empty string up to 200 characters."
        }
        val rawContent = args.field("content")
        val content = rawContent?.asStringOrNull()
        if (rawContent != null && (content == null || content.length > 50_000)) {
            return@action "Error: 'content' must be a string up to 50000 characters."
        }
        val rawTags = args.field("tags")
        val tags = rawTags.asValidatedTags()
        if (rawTags != null && tags == null) {
            return@action "Error: 'tags' must be an array of up to 20 non-empty strings."
        }
        val rawPinned = args.field("pinned")
        val pinned = rawPinned?.asBoolOrNull()
        if (rawPinned != null && pinned == null) return@action "Error: 'pinned' must be a boolean."
        val rawColor = args.field("color")
        val color = rawColor?.asStringOrNull()?.trim()
        if (rawColor != null && (color == null || color.length > 50)) {
            return@action "Error: 'color' must be a string up to 50 characters."
        }
        if (title == null && content == null && tags == null && pinned == null && color == null) {
            return@action "Error: Provide at least one field to update."
        }
        store?.update(id, title, content, tags, pinned, color)
            ?: "Error: Note storage is unavailable."
    }

    action(
        name = "delete_notes",
        description = "Permanently deletes one saved note by ID; requires explicit user intent.",
        "id" to ToolSchema.integer("Existing note ID."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive note ID."
        store?.delete(id) ?: "Error: Note storage is unavailable."
    }

    action(
        name = "list_notes",
        description = "Lists saved notes, optionally filtered by pinned status.",
        "pinned" to ToolSchema.string(
            "Pinned filter.",
            values = listOf("true", "false", "all"),
        ),
        "limit" to ToolSchema.integer(
            "Maximum results (1-100; default 20).",
            minimum = 1,
            maximum = 100,
            default = 20,
        ),
    ) { args ->
        val rawPinned = args.field("pinned")
        val pinned = if (rawPinned == null) {
            null
        } else {
            rawPinned.asBoolOrNull() ?: when (rawPinned.asStringOrNull()?.lowercase()) {
                "all" -> null
                "true" -> true
                "false" -> false
                else -> return@action "Error: 'pinned' must be 'true', 'false', 'all', or a boolean."
            }
        }
        val limit = args.field("limit").boundedLimit(default = 20, maximum = 100)
            ?: return@action "Error: 'limit' must be between 1 and 100."
        store?.list(pinned, limit) ?: "Error: Note storage is unavailable."
    }

    action(
        name = "search_notes",
        description = "Searches saved note titles and content.",
        "query" to ToolSchema.string("Non-empty search query.", values = emptyList()),
        "tags" to ToolSchema.string("Optional tag filter."),
        "limit" to ToolSchema.integer(
            "Maximum results (1-50; default 10).",
            minimum = 1,
            maximum = 50,
            default = 10,
        ),
        required = listOf("query"),
    ) { args ->
        val query = args.field("query").asStringOrNull()?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'query' is required."
        if (query.length > 500) return@action "Error: 'query' cannot exceed 500 characters."
        val tags = args.field("tags").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
        val limit = args.field("limit").boundedLimit(default = 10, maximum = 50)
            ?: return@action "Error: 'limit' must be between 1 and 50."
        store?.search(query, tags, limit) ?: "Error: Note storage is unavailable."
    }
}

private fun com.naira.assistant.util.JsonValue?.asPositiveId(): String? =
    asIntegerLongOrNull()?.takeIf { it > 0 }?.toString()

private fun com.naira.assistant.util.JsonValue?.asIntegerLongOrNull(): Long? =
    asNumberOrNull()
        ?.takeIf {
            it.isFinite() &&
                it % 1.0 == 0.0 &&
                it >= Long.MIN_VALUE.toDouble() &&
                it < Long.MAX_VALUE.toDouble()
        }
        ?.toLong()

private fun com.naira.assistant.util.JsonValue?.boundedLimit(default: Int, maximum: Int): Int? {
    if (this == null) return default
    val value = asNumberOrNull()?.takeIf {
        it.isFinite() && it % 1.0 == 0.0
    }?.toInt()
    return value?.takeIf { it in 1..maximum }
}

private fun com.naira.assistant.util.JsonValue?.asValidatedTags(): List<String>? {
    if (this == null) return null
    val values = asArrayOrNull() ?: return null
    if (values.size > 20) return null
    val tags = asStringList()
    if (tags.size != values.size || tags.any { it.isBlank() || it.length > 50 }) return null
    if (tags.distinct().size != tags.size) return null
    return tags
}

