package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.TodoStore
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject

/** To-do tools: each capability is its own independent tool over the local to-do store. */
object TodoManagement : ToolManagement() {

    private val priorityProperty = ToolProperty(
        type = "string",
        description = "Task priority.",
        enum = listOf("low", "normal", "high", "urgent"),
    )

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "read_todo",
            description = "Reads one saved task by its numeric ID. Use when the user asks to inspect a specific task. Use the exact ID from list_todos or search_todos; never invent an ID.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing task ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(readTodo(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "create_todo",
            description = "Creates a task with a required title and optional notes, due date, priority, tags, and list. Use when the user asks to add a task or to-do item. Do not use for calendar events or timed alerts.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Concise task title."),
                    "notes" to ToolProperty("string", "Optional task details."),
                    "due_at_ms" to ToolProperty("integer", "Optional positive Unix timestamp in milliseconds."),
                    "priority" to priorityProperty,
                    "tags" to ToolProperty("array", "Short task tags.", items = ToolProperty("string", "A task tag.")),
                    "list_name" to ToolProperty("string", "Task list name; defaults to inbox."),
                ),
                required = listOf("title"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(createTodo(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "update_todo",
            description = "Updates only the supplied fields of an existing task and preserves omitted fields. Use when the user asks to edit a task's title, notes, due date, priority, tags, list, or completion state. Use an exact task ID and provide at least one field to change.",
            parameters = ToolParameters(
                properties = mapOf(
                    "id" to ToolProperty("integer", "Existing task ID."),
                    "title" to ToolProperty("string", "Replacement task title."),
                    "notes" to ToolProperty("string", "Replacement task details."),
                    "due_at_ms" to ToolProperty("integer", "Replacement due Unix timestamp in milliseconds."),
                    "priority" to priorityProperty,
                    "tags" to ToolProperty("array", "Replacement task tags.", items = ToolProperty("string", "A task tag.")),
                    "list_name" to ToolProperty("string", "Replacement task list name."),
                    "done" to ToolProperty("boolean", "Completion state."),
                ),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(updateTodo(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "delete_todo",
            description = "Permanently deletes one saved task by its numeric ID. Use only when the user explicitly asks to delete that task; use the exact ID from task results.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing task ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(deleteTodo(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "list_todos",
            description = "Lists saved tasks with optional completion, priority, and list filters. Use when the user wants to browse tasks. Defaults to every task when no completion filter is supplied.",
            parameters = ToolParameters(
                properties = mapOf(
                    "done" to ToolProperty("boolean", "Optional completion filter; omit to include both done and open tasks."),
                    "priority" to priorityProperty,
                    "list_name" to ToolProperty("string", "Optional task list filter."),
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(listTodos(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "search_todos",
            description = "Searches saved tasks by keyword or phrase. Use when the user wants to find a task by its wording. Use list_todos to browse without a query.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Non-empty search query."),
                    "list_name" to ToolProperty("string", "Optional task list filter."),
                    "limit" to ToolProperty("integer", "Maximum results (1-50; default 10)."),
                ),
                required = listOf("query"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(searchTodos(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "mark_todo_done",
            description = "Marks one saved task as complete by its numeric ID. Use only when the user asks to complete that task; use the exact ID from task results.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing task ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(markTodoDone(args, environment.todoStore))
            },
        ),
        managedTool(
            name = "mark_todo_undone",
            description = "Reopens a completed task by its numeric ID. Use when the user asks to undo completion or reopen a task.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing task ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(markTodoUndone(args, environment.todoStore))
            },
        ),
    )

    private suspend fun readTodo(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive todo ID."
        return storage.read(id.toString())
    }

    private suspend fun createTodo(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val title = ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
            ?: return "Error: 'title' is required."
        val notes = ToolJson.stringValue(args, "notes")?.trim() ?: ""
        val dueAtMs = if (args.containsKey("due_at_ms")) {
            ToolJson.longValue(args, "due_at_ms")
                ?: return "Error: 'due_at_ms' must be an integer."
        } else {
            0L
        }
        if (dueAtMs < 0) return "Error: 'due_at_ms' cannot be negative."
        val priority = if (args.containsKey("priority")) {
            validatePriority(args)
                ?: return "Error: 'priority' must be one of low, normal, high, urgent."
        } else {
            "normal"
        }
        val tags = if (args.containsKey("tags")) {
            val raw = ToolJson.stringListValue(args, "tags")
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
            validateTags(raw, max = 20)
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
        } else {
            emptyList()
        }
        val listName = if (args.containsKey("list_name")) {
            ToolJson.stringValue(args, "list_name")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'list_name' must be a non-empty string."
        } else {
            "inbox"
        }
        return storage.create(title, notes, dueAtMs, priority, tags, listName)
    }

    private suspend fun updateTodo(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive todo ID."
        val title = if (args.containsKey("title")) {
            ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'title' must be a non-empty string."
        } else {
            null
        }
        val notes = if (args.containsKey("notes")) {
            ToolJson.stringValue(args, "notes")
                ?: return "Error: 'notes' must be a string."
        } else {
            null
        }
        val done = if (args.containsKey("done")) {
            ToolJson.boolValue(args, "done")
                ?: return "Error: 'done' must be a boolean."
        } else {
            null
        }
        val dueAtMs = if (args.containsKey("due_at_ms")) {
            ToolJson.longValue(args, "due_at_ms")?.takeIf { it >= 0 }
                ?: return "Error: 'due_at_ms' must be a non-negative integer."
        } else {
            null
        }
        val priority = if (args.containsKey("priority")) {
            validatePriority(args)
                ?: return "Error: 'priority' must be one of low, normal, high, urgent."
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
        val listName = if (args.containsKey("list_name")) {
            ToolJson.stringValue(args, "list_name")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'list_name' must be a non-empty string."
        } else {
            null
        }
        if (title == null && notes == null && done == null && dueAtMs == null &&
            priority == null && tags == null && listName == null
        ) {
            return "Error: Provide at least one field to update."
        }
        return storage.update(id.toString(), title, notes, done, dueAtMs, priority, tags, listName)
    }

    private suspend fun deleteTodo(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive todo ID."
        return storage.delete(id.toString())
    }

    private suspend fun listTodos(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val done = if (args.containsKey("done")) {
            ToolJson.boolValue(args, "done")
                ?: return "Error: 'done' must be a boolean."
        } else {
            null
        }
        val priority = if (args.containsKey("priority")) {
            validatePriority(args)
                ?: return "Error: 'priority' must be one of low, normal, high, urgent."
        } else {
            null
        }
        val listName = if (args.containsKey("list_name")) {
            ToolJson.stringValue(args, "list_name")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'list_name' must be a non-empty string."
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
        return storage.list(done, priority, listName, limit)
    }

    private suspend fun searchTodos(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val query = ToolJson.stringValue(args, "query")?.trim()?.takeIf(String::isNotEmpty)
            ?: return "Error: 'query' is required."
        val listName = if (args.containsKey("list_name")) {
            ToolJson.stringValue(args, "list_name")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'list_name' must be a non-empty string."
        } else {
            null
        }
        val limit = if (args.containsKey("limit")) {
            ToolJson.intValue(args, "limit")
                ?: return "Error: 'limit' must be an integer."
        } else {
            10
        }
        if (limit !in 1..50) return "Error: 'limit' must be between 1 and 50."
        return storage.search(query, listName, limit)
    }

    private suspend fun markTodoDone(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive todo ID."
        return storage.markDone(id.toString())
    }

    private suspend fun markTodoUndone(args: JsonObject, store: TodoStore?): String {
        val storage = store ?: return "Error: Todo storage is unavailable."
        val id = ToolJson.longValue(args, "id")?.takeIf { it > 0 }
            ?: return "Error: 'id' must be a positive todo ID."
        return storage.markUndone(id.toString())
    }

    private fun validatePriority(args: JsonObject): String? =
        ToolJson.stringValue(args, "priority")
            ?.trim()
            ?.lowercase()
            ?.takeIf { it in setOf("low", "normal", "high", "urgent") }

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
