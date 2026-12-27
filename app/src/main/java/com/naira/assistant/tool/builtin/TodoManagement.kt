package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.domain.callback.TodoStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val TODO_MANAGEMENT_TOOL_NAME = "todo_management"

@Suppress("EnumEntryName")
@Serializable
enum class TodoManagementAction {
    @SerialName("read_todos") read_todos,
    @SerialName("create_todos") create_todos,
    @SerialName("update_todos") update_todos,
    @SerialName("delete_todos") delete_todos,
    @SerialName("list_todos") list_todos,
    @SerialName("search_todos") search_todos,
    @SerialName("mark_todos_done") mark_todos_done,
    @SerialName("mark_todos_undone") mark_todos_undone,
}

@Suppress("EnumEntryName")
@Serializable
enum class TodoPriorityValue {
    @SerialName("low") low,
    @SerialName("normal") normal,
    @SerialName("high") high,
    @SerialName("urgent") urgent,
}

@Serializable
data class TodoManagementArgs(
    @property:LLMDescription("Existing todo ID.")
    val id: Long? = null,
    @property:LLMDescription("Todo capability to run.")
    val action: TodoManagementAction,
    @property:LLMDescription("Concise todo title or replacement title.")
    val title: String? = null,
    @property:LLMDescription("Optional todo details.")
    val notes: String? = null,
    @property:LLMDescription("Optional positive Unix timestamp in milliseconds.")
    val due_at_ms: Long? = null,
    @property:LLMDescription("Todo priority.")
    val priority: TodoPriorityValue? = null,
    @property:LLMDescription("Short todo tags.")
    val tags: List<String>? = null,
    @property:LLMDescription("Optional todo list name.")
    val list_name: String? = null,
    @property:LLMDescription("Completion state.")
    val done: Boolean? = null,
    @property:LLMDescription("Non-empty search query.")
    val query: String? = null,
    @property:LLMDescription("Maximum results.")
    val limit: Int? = null,
)

fun todoManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = TODO_MANAGEMENT_TOOL_NAME,
        description = """
            **Purpose:** Creates, reads, updates, lists, searches, completes, reopens, and deletes user todos.
            **Mandatory trigger:** Use for tasks the user wants to save, find, edit, complete, reopen, list, or remove.
            **No guessing:** Use exact IDs from todo results; do not infer which todo to change.
            **Do not use (negative rule):** Do not delete or complete a todo unless the user's request explicitly matches that action.
            **Prerequisites:** Use action `create_todos`, `read_todos`, `update_todos`, `delete_todos`, `list_todos`, `search_todos`, `mark_todos_done`, or `mark_todos_undone`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Todo capability to run. One of: read_todos, create_todos, update_todos, delete_todos, list_todos, search_todos, mark_todos_done, mark_todos_undone."),
                "id" to ToolProperty("integer", "Existing todo ID."),
                "title" to ToolProperty("string", "Concise todo title or replacement title."),
                "notes" to ToolProperty("string", "Optional todo details."),
                "due_at_ms" to ToolProperty("integer", "Optional positive Unix timestamp in milliseconds."),
                "priority" to ToolProperty("string", "Todo priority. One of: low, normal, high, urgent."),
                "tags" to ToolProperty("array", "Short todo tags.", items = ToolProperty("string", "A todo tag.")),
                "list_name" to ToolProperty("string", "Optional todo list name."),
                "done" to ToolProperty("boolean", "Completion state."),
                "query" to ToolProperty("string", "Non-empty search query."),
                "limit" to ToolProperty("integer", "Maximum results."),
            ),
            required = listOf("action"),
        ),
    ),
)

internal suspend fun executeTodoManagement(
    args: TodoManagementArgs,
    store: TodoStore?,
): String {
    val storage = store ?: return "Error: Todo storage is unavailable."
    return when (args.action) {
        TodoManagementAction.read_todos -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive todo ID."
            storage.read(id.toString())
        }

        TodoManagementAction.create_todos -> {
            val title = args.title?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'title' is required."
            val notes = args.notes?.trim() ?: ""
            val dueAtMs = args.due_at_ms ?: 0L
            if (dueAtMs < 0) return "Error: 'due_at_ms' cannot be negative."
            val priority = args.priority?.name ?: "normal"
            val tags = validateTags(args.tags, max = 20, allowNull = false)
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
            val listName = args.list_name?.trim()?.takeIf(String::isNotEmpty) ?: "inbox"
            storage.create(title, notes, dueAtMs, priority, tags, listName)
        }

        TodoManagementAction.update_todos -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive todo ID."
            val title = args.title?.trim()?.takeIf(String::isNotEmpty)
            val notes = args.notes?.trim()?.takeIf(String::isNotEmpty)
            val done = args.done
            val dueAtMs = args.due_at_ms
            val priority = args.priority?.name
            val tags = validateTags(args.tags, max = 20, allowNull = true)
                ?: return "Error: 'tags' must be an array of up to 20 non-empty strings."
            val listName = args.list_name?.trim()?.takeIf(String::isNotEmpty)
            if (title == null && notes == null && done == null && dueAtMs == null &&
                priority == null && tags == null && listName == null
            ) {
                return "Error: Provide at least one field to update."
            }
            storage.update(id.toString(), title, notes, done, dueAtMs, priority, tags, listName)
        }

        TodoManagementAction.delete_todos -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive todo ID."
            storage.delete(id.toString())
        }

        TodoManagementAction.list_todos -> {
            val limit = args.limit ?: 20
            if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
            storage.list(
                done = args.done,
                priority = args.priority?.name,
                listName = args.list_name?.trim()?.takeIf(String::isNotEmpty),
                limit = limit,
            )
        }

        TodoManagementAction.search_todos -> {
            val query = args.query?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'query' is required."
            val limit = args.limit ?: 10
            if (limit !in 1..50) return "Error: 'limit' must be between 1 and 50."
            storage.search(
                query = query,
                listName = args.list_name?.trim()?.takeIf(String::isNotEmpty),
                limit = limit,
            )
        }

        TodoManagementAction.mark_todos_done -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive todo ID."
            storage.markDone(id.toString())
        }

        TodoManagementAction.mark_todos_undone -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive todo ID."
            storage.markUndone(id.toString())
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
