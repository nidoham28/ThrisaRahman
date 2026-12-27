package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.NotesStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

const val NOTES_MANAGEMENT_TOOL_NAME = "notes_management"

@Suppress("EnumEntryName")
@Serializable
enum class NotesManagementAction {
    @SerialName("read_notes") read_notes,
    @SerialName("create_notes") create_notes,
    @SerialName("update_notes") update_notes,
    @SerialName("delete_notes") delete_notes,
    @SerialName("list_notes") list_notes,
    @SerialName("search_notes") search_notes,
}

@Serializable
data class NotesManagementArgs(
    val id: Long? = null,
    val action: NotesManagementAction,
    val title: String? = null,
    val content: String? = null,
    val tags: List<String>? = null,
    val pinned: Boolean? = null,
    val color: String? = null,
    val limit: Int? = null,
    val query: String? = null,
)

/** Notes tool: name, description, schema and CRUD execution all live here. */
object NotesManagement : ToolManagement() {

    override val name: String = NOTES_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Creates, reads, updates, searches, lists, and deletes saved user notes. Use for notes that the user asked to save, find, edit, list, or remove. Set action to create_notes, read_notes, update_notes, delete_notes, list_notes, or search_notes; use exact IDs from note results and do not infer which note to change. Do not store or delete a note unless the action matches the user's intent, and confirm destructive actions are explicitly requested."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Notes capability to run. One of: read_notes, create_notes, update_notes, delete_notes, list_notes, search_notes."),
            "id" to ToolProperty("integer", "Existing note ID."),
            "title" to ToolProperty("string", "Concise note title or replacement title."),
            "content" to ToolProperty("string", "Note body or replacement body."),
            "tags" to ToolProperty("array", "Short note tags.", items = ToolProperty("string", "A note tag.")),
            "pinned" to ToolProperty("boolean", "Whether the note is pinned."),
            "color" to ToolProperty("string", "Optional note color label."),
            "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
            "query" to ToolProperty("string", "Non-empty search query."),
        ),
        required = listOf("action"),
    )

    override val settingsPermissionRequired: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult =
        ToolResults.managementCall(name, args, NotesManagementArgs.serializer()) { decoded ->
            executeNotesManagement(decoded, environment.notesStore)
        }

    private suspend fun executeNotesManagement(
        args: NotesManagementArgs,
        store: NotesStore?,
    ): String {
        val storage = store ?: return "Error: Note storage is unavailable."
        return when (args.action) {
            NotesManagementAction.read_notes -> {
                val id = args.id?.takeIf { it > 0 }
                    ?: return "Error: 'id' must be a positive note ID."
                storage.read(id.toString())
            }

            NotesManagementAction.create_notes -> {
                val title = args.title?.trim()?.takeIf(String::isNotEmpty)
                    ?: return "Error: 'title' is required."
                if (title.length > 200) return "Error: 'title' cannot exceed 200 characters."
                val content = args.content?.takeIf(String::isNotEmpty) ?: ""
                if (content.length > 50_000) return "Error: 'content' cannot exceed 50000 characters."
                val tags = validateTags(args.tags, max = 20, allowNull = false)
                    ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
                val color = args.color?.trim() ?: ""
                if (color.length > 50) return "Error: 'color' cannot exceed 50 characters."
                storage.create(title, content, tags, args.pinned ?: false, color)
            }

            NotesManagementAction.update_notes -> {
                val id = args.id?.takeIf { it > 0 }
                    ?: return "Error: 'id' must be a positive note ID."
                val title = args.title?.trim()?.takeIf(String::isNotEmpty)
                if (args.title != null && (title == null || title.length > 200)) {
                    return "Error: 'title' must be a non-empty string up to 200 characters."
                }
                val content = args.content
                if (content != null && content.length > 50_000) {
                    return "Error: 'content' must be a string up to 50000 characters."
                }
                val tags = validateTags(args.tags, max = 20, allowNull = true)
                    ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
                val color = args.color?.trim()
                if (args.color != null && (color == null || color.length > 50)) {
                    return "Error: 'color' must be a string up to 50 characters."
                }
                if (title == null && content == null && tags == null && args.pinned == null && color == null) {
                    return "Error: Provide at least one field to update."
                }
                storage.update(id.toString(), title, content, tags, args.pinned, color)
            }

            NotesManagementAction.delete_notes -> {
                val id = args.id?.takeIf { it > 0 }
                    ?: return "Error: 'id' must be a positive note ID."
                storage.delete(id.toString())
            }

            NotesManagementAction.list_notes -> {
                val limit = args.limit ?: 20
                if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
                storage.list(args.pinned, limit)
            }

            NotesManagementAction.search_notes -> {
                val query = args.query?.trim()?.takeIf(String::isNotEmpty)
                    ?: return "Error: 'query' is required."
                if (query.length > 500) return "Error: 'query' cannot exceed 500 characters."
                val limit = args.limit ?: 10
                if (limit !in 1..50) return "Error: 'limit' must be between 1 and 50."
                storage.search(query, null, limit)
            }
        }
    }

    private fun validateTags(
        tags: List<String>?,
        max: Int,
        allowNull: Boolean,
    ): List<String>? {
        if (tags == null) return if (allowNull) null else emptyList()
        if (tags.size > max) return null
        if (tags.any { it.isBlank() || it.length > 50 }) return null
        if (tags.distinct().size != tags.size) return null
        return tags
    }
}
