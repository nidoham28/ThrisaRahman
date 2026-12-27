package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.NotesStore
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject

/** Notes tools: each capability is its own independent tool over the local notes store. */
object NotesManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "read_note",
            description = "Reads one saved note by its numeric ID. Use when the user wants to open or inspect a specific note. Use the exact ID returned by list_notes or search_notes; never invent a note ID.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing note ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(readNote(args, environment.notesStore))
            },
        ),
        managedTool(
            name = "create_note",
            description = "Saves a new note with a title and optional content, tags, pin state, and color. Use when the user asks to write down or save a note. A meaningful title is required; never invent content the user did not supply.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Concise note title (up to 200 characters)."),
                    "content" to ToolProperty("string", "Note body."),
                    "tags" to ToolProperty("array", "Short note tags.", items = ToolProperty("string", "A note tag.")),
                    "pinned" to ToolProperty("boolean", "Whether the note is pinned."),
                    "color" to ToolProperty("string", "Optional note color label."),
                ),
                required = listOf("title"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(createNote(args, environment.notesStore))
            },
        ),
        managedTool(
            name = "update_note",
            description = "Updates only the supplied fields of an existing note and preserves omitted fields. Use when the user asks to edit a specific saved note. Use an exact note ID from note results and provide at least one field to change.",
            parameters = ToolParameters(
                properties = mapOf(
                    "id" to ToolProperty("integer", "Existing note ID."),
                    "title" to ToolProperty("string", "Replacement title."),
                    "content" to ToolProperty("string", "Replacement note body."),
                    "tags" to ToolProperty("array", "Replacement note tags.", items = ToolProperty("string", "A note tag.")),
                    "pinned" to ToolProperty("boolean", "Whether the note is pinned."),
                    "color" to ToolProperty("string", "Replacement color label."),
                ),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(updateNote(args, environment.notesStore))
            },
        ),
        managedTool(
            name = "delete_note",
            description = "Permanently deletes one saved note by its numeric ID. Use only when the user explicitly asks to delete that note; use the exact ID from note results.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing note ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(deleteNote(args, environment.notesStore))
            },
        ),
        managedTool(
            name = "list_notes",
            description = "Lists saved notes, optionally filtered by pinned state. Use when the user wants to browse their notes without a search phrase.",
            parameters = ToolParameters(
                properties = mapOf(
                    "pinned" to ToolProperty("boolean", "Optional pinned-state filter."),
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(listNotes(args, environment.notesStore))
            },
        ),
        managedTool(
            name = "search_notes",
            description = "Searches saved notes by keyword or phrase. Use when the user wants to find a note by its wording. Use list_notes to browse without a query.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Non-empty search query."),
                    "limit" to ToolProperty("integer", "Maximum results (1-50; default 10)."),
                ),
                required = listOf("query"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(searchNotes(args, environment.notesStore))
            },
        ),
    )

    private suspend fun readNote(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive note ID."
        return storage.read(id.toString())
    }

    private suspend fun createNote(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val title = ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
            ?: return "Error: 'title' is required."
        if (title.length > 200) return "Error: 'title' cannot exceed 200 characters."
        val content = ToolJson.stringValue(args, "content")?.takeIf(String::isNotEmpty) ?: ""
        if (content.length > 50_000) return "Error: 'content' cannot exceed 50000 characters."
        val tags = if (args.containsKey("tags")) {
            val parsed = ToolJson.stringListValue(args, "tags")
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
            parsed.takeIf { validateTags(it, max = 20) != null }
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
        } else {
            emptyList()
        }
        val color = ToolJson.stringValue(args, "color")?.trim() ?: ""
        if (color.length > 50) return "Error: 'color' cannot exceed 50 characters."
        val pinned = if (args.containsKey("pinned")) {
            ToolJson.boolValue(args, "pinned")
                ?: return "Error: 'pinned' must be a boolean."
        } else {
            false
        }
        return storage.create(title, content, tags, pinned, color)
    }

    private suspend fun updateNote(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive note ID."
        val title = if (args.containsKey("title")) {
            ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
                ?.takeIf { it.length <= 200 }
                ?: return "Error: 'title' must be a non-empty string up to 200 characters."
        } else {
            null
        }
        val content = if (args.containsKey("content")) {
            ToolJson.stringValue(args, "content")
                ?.takeIf { it.length <= 50_000 }
                ?: return "Error: 'content' must be a string up to 50000 characters."
        } else {
            null
        }
        val tags = if (args.containsKey("tags")) {
            val raw = ToolJson.stringListValue(args, "tags")
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
            validateTags(raw, max = 20)
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
        } else {
            null
        }
        val pinned = if (args.containsKey("pinned")) {
            ToolJson.boolValue(args, "pinned")
                ?: return "Error: 'pinned' must be a boolean."
        } else {
            null
        }
        val color = if (args.containsKey("color")) {
            ToolJson.stringValue(args, "color")?.trim()?.takeIf { it.length <= 50 }
                ?: return "Error: 'color' must be a string up to 50 characters."
        } else {
            null
        }
        if (title == null && content == null && tags == null && pinned == null && color == null) {
            return "Error: Provide at least one field to update."
        }
        return storage.update(id.toString(), title, content, tags, pinned, color)
    }

    private suspend fun deleteNote(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive note ID."
        return storage.delete(id.toString())
    }

    private suspend fun listNotes(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val pinned = if (args.containsKey("pinned")) {
            ToolJson.boolValue(args, "pinned")
                ?: return "Error: 'pinned' must be a boolean."
        } else {
            null
        }
        val limit = if (args.containsKey("limit")) {
            ToolJson.intValue(args, "limit")
                ?: return "Error: 'limit' must be an integer."
        } else {
            20
        }
        if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
        return storage.list(pinned, limit)
    }

    private suspend fun searchNotes(args: JsonObject, store: NotesStore?): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        val query = ToolJson.stringValue(args, "query")?.trim()?.takeIf(String::isNotEmpty)
            ?: return "Error: 'query' is required."
        if (query.length > 500) return "Error: 'query' cannot exceed 500 characters."
        val limit = if (args.containsKey("limit")) {
            ToolJson.intValue(args, "limit")
                ?: return "Error: 'limit' must be an integer."
        } else {
            10
        }
        if (limit !in 1..50) return "Error: 'limit' must be between 1 and 50."
        return storage.search(query, null, limit)
    }

    private fun validateTags(
        tags: List<String>,
        max: Int,
    ): List<String>? {
        if (tags.size > max) return null
        if (tags.any { it.isBlank() || it.length > 50 }) return null
        if (tags.distinct().size != tags.size) return null
        return tags
    }
}
