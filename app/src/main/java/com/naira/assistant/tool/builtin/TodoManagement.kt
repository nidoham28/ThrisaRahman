package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.TodoStore
import com.naira.assistant.util.asArrayOrNull
import com.naira.assistant.util.asBoolOrNull
import com.naira.assistant.util.asNumberOrNull
import com.naira.assistant.util.asStringList
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

const val TODO_MANAGEMENT_TOOL_NAME = "todo_management"

fun createTodoTool(store: TodoStore): Tool = buildTodoTool(store)

fun todoManagementToolSpec(): ToolSpec = buildTodoTool(null).let { tool ->
    ToolSpec(tool.name, tool.description, tool.parametersSchema)
}

private fun buildTodoTool(store: TodoStore?): Tool = actionTool(
    name = TODO_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Creates, reads, updates, lists, searches, completes, reopens, and deletes user todos.
        **Mandatory trigger:** Use for tasks the user wants to save, find, edit, complete, reopen, list, or remove.
        **No guessing:** Use exact IDs from todo results; do not infer which todo to change.
        **Do not use (negative rule):** Do not delete or complete a todo unless the user's request explicitly matches that action.
        **Prerequisites:** Use action `create_todos`, `read_todos`, `update_todos`, `delete_todos`, `list_todos`, `search_todos`, `mark_todos_done`, or `mark_todos_undone`.
    """.trimIndent(),
) {
    action("read_todos", "Reads one todo by numeric ID.",
        "id" to ToolSchema.integer("Existing todo ID."),
        required = listOf("id"),
    ) { args -> store?.read(args.field("id").asPositiveId() ?: return@action "Error: 'id' must be a positive todo ID.")
        ?: "Error: Todo storage is unavailable." }

    action("create_todos", "Creates a todo.",
        "title" to ToolSchema.string("Concise todo title."),
        "notes" to ToolSchema.string("Optional todo details."),
        "due_at_ms" to ToolSchema.integer("Optional positive Unix timestamp in milliseconds."),
        "priority" to ToolSchema.string("Todo priority.", values = listOf("low", "normal", "high", "urgent")),
        "tags" to ToolSchema.array(ToolSchema.string("Short todo tag.")),
        "list_name" to ToolSchema.string("Optional todo list name."),
        required = listOf("title"),
    ) { args ->
        val title = args.field("title").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'title' is required."
        val notes = args.field("notes").asStringOrNull()?.trim() ?: ""
        val dueAtMs = args.field("due_at_ms").asLongOrNull()
            ?: if (args.field("due_at_ms") == null) 0L else return@action "Error: 'due_at_ms' must be an integer."
        if (dueAtMs < 0) return@action "Error: 'due_at_ms' cannot be negative."
        val priority = args.field("priority").asStringOrNull() ?: "normal"
        if (priority !in listOf("low", "normal", "high", "urgent")) return@action "Error: Invalid priority."
        val rawTags = args.field("tags")
        val tags = if (rawTags == null) emptyList() else rawTags.asValidatedTags()
            ?: return@action "Error: 'tags' must be an array of up to 20 non-empty strings."
        val listName = args.field("list_name").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty) ?: "inbox"
        store?.create(title, notes, dueAtMs, priority, tags, listName)
            ?: "Error: Todo storage is unavailable."
    }

    action("update_todos", "Updates an existing todo.",
        "id" to ToolSchema.integer("Existing todo ID."),
        "title" to ToolSchema.string("Replacement title."),
        "notes" to ToolSchema.string("Replacement details."),
        "done" to ToolSchema.boolean("Completion state."),
        "due_at_ms" to ToolSchema.integer("Due timestamp in milliseconds."),
        "priority" to ToolSchema.string("Todo priority.", values = listOf("low", "normal", "high", "urgent")),
        "tags" to ToolSchema.array(ToolSchema.string("Replacement tag.")),
        "list_name" to ToolSchema.string("Replacement todo list name."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId() ?: return@action "Error: 'id' must be a positive todo ID."
        val title = args.field("title").asOptionalString()
        val notes = args.field("notes").asOptionalString()
        val done = args.field("done").asOptionalBool()
        val dueAtMs = args.field("due_at_ms").asOptionalLong()
        val priority = args.field("priority").asOptionalString()?.lowercase()
        val rawTags = args.field("tags")
        val tags = if (rawTags == null) null else rawTags.asValidatedTags()
            ?: return@action "Error: 'tags' must be an array of up to 20 non-empty strings."
        val listName = args.field("list_name").asOptionalString()
        if (title == null && notes == null && done == null && dueAtMs == null && priority == null && tags == null && listName == null) {
            return@action "Error: Provide at least one field to update."
        }
        store?.update(id, title, notes, done, dueAtMs, priority, tags, listName)
            ?: "Error: Todo storage is unavailable."
    }

    action("delete_todos", "Permanently deletes a todo.",
        "id" to ToolSchema.integer("Existing todo ID."),
        required = listOf("id"),
    ) { args -> store?.delete(args.field("id").asPositiveId() ?: return@action "Error: 'id' must be a positive todo ID.")
        ?: "Error: Todo storage is unavailable." }

    action("list_todos", "Lists todos with optional filters.",
        "done" to ToolSchema.boolean("Filter by completion state."),
        "priority" to ToolSchema.string("Optional priority filter.", values = listOf("low", "normal", "high", "urgent")),
        "list_name" to ToolSchema.string("Optional todo list filter."),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 100, default = 20),
    ) { args ->
        val done = args.field("done").asOptionalBool()
        val priority = args.field("priority").asStringOrNull()?.lowercase()
        val listName = args.field("list_name").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
        val limit = args.field("limit").boundedLimit(20, 100) ?: return@action "Error: 'limit' must be between 1 and 100."
        store?.list(done, priority, listName, limit) ?: "Error: Todo storage is unavailable."
    }

    action("search_todos", "Searches todo titles and notes.",
        "query" to ToolSchema.string("Non-empty search query."),
        "list_name" to ToolSchema.string("Optional todo list filter."),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 50, default = 10),
        required = listOf("query"),
    ) { args ->
        val query = args.field("query").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'query' is required."
        val listName = args.field("list_name").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
        val limit = args.field("limit").boundedLimit(10, 50) ?: return@action "Error: 'limit' must be between 1 and 50."
        store?.search(query, listName, limit) ?: "Error: Todo storage is unavailable."
    }

    action("mark_todos_done", "Marks a todo complete.",
        "id" to ToolSchema.integer("Existing todo ID."),
        required = listOf("id"),
    ) { args -> store?.markDone(args.field("id").asPositiveId() ?: return@action "Error: 'id' must be a positive todo ID.")
        ?: "Error: Todo storage is unavailable." }

    action("mark_todos_undone", "Reopens a completed todo.",
        "id" to ToolSchema.integer("Existing todo ID."),
        required = listOf("id"),
    ) { args -> store?.markUndone(args.field("id").asPositiveId() ?: return@action "Error: 'id' must be a positive todo ID.")
        ?: "Error: Todo storage is unavailable." }
}

private fun com.naira.assistant.util.JsonValue?.asPositiveId(): String? = asLongOrNull()?.takeIf { it > 0 }?.toString()
private fun com.naira.assistant.util.JsonValue?.asLongOrNull(): Long? = asNumberOrNull()?.takeIf { it.isFinite() && it % 1.0 == 0.0 }?.toLong()
private fun com.naira.assistant.util.JsonValue?.asOptionalString(): String? = this?.asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
private fun com.naira.assistant.util.JsonValue?.asOptionalBool(): Boolean? = this?.asBoolOrNull()
private fun com.naira.assistant.util.JsonValue?.asOptionalLong(): Long? = this?.asLongOrNull()
private fun com.naira.assistant.util.JsonValue?.boundedLimit(default: Int, maximum: Int): Int? {
    if (this == null) return default
    return asLongOrNull()?.takeIf { it in 1..maximum.toLong() }?.toInt()
}
private fun com.naira.assistant.util.JsonValue?.asValidatedTags(): List<String>? {
    if (this == null) return null
    val values = asArrayOrNull() ?: return null
    if (values.size > 20) return null
    val tags = asStringList()
    return tags.takeIf { it.size == values.size && it.none { tag -> tag.isBlank() || tag.length > 50 } && it.distinct().size == it.size }
}
