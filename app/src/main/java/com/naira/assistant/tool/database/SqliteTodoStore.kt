package com.naira.assistant.tool.database

import com.naira.assistant.core.database.todo.TodoItem
import com.naira.assistant.core.database.todo.TodoPriority
import com.naira.assistant.core.database.todo.TodoRepository
import com.naira.assistant.tool.domain.callback.TodoStore
import kotlinx.serialization.json.Json

class SqliteTodoStore(private val repository: TodoRepository) : TodoStore {
    override suspend fun read(id: String): String {
        val todoId = id.toLongOrNull() ?: return invalidId()
        val todo = repository.getById(todoId) ?: return "Error: Todo #$todoId was not found."
        return Json.encodeToString(todo)
    }

    override suspend fun create(title: String, notes: String, dueAtMs: Long, priority: String, tags: List<String>, listName: String): String {
        val todo = repository.insert(title, notes, dueAtMs, TodoPriority.fromId(priority), tags, listName, "ai_tool")
        return "Todo #${todo.id} successfully created.\n${Json.encodeToString(todo)}"
    }

    override suspend fun update(id: String, title: String?, notes: String?, done: Boolean?, dueAtMs: Long?, priority: String?, tags: List<String>?, listName: String?): String {
        val todoId = id.toLongOrNull() ?: return invalidId()
        val todo = repository.update(todoId, title, notes, done, dueAtMs, priority?.let(TodoPriority::fromId), tags, listName)
            ?: return "Error: Todo #$todoId was not found."
        return "Todo #$todoId successfully updated.\n${Json.encodeToString(todo)}"
    }

    override suspend fun delete(id: String): String {
        val todoId = id.toLongOrNull() ?: return invalidId()
        if (!repository.delete(todoId)) return "Error: Todo #$todoId was not found."
        return "Todo #$todoId was successfully deleted."
    }

    override suspend fun list(done: Boolean?, priority: String?, listName: String?, limit: Int): String {
        val todos = repository.getAll(done, priority, listName, limit)
        return todos.toJsonOrEmpty()
    }

    override suspend fun search(query: String, listName: String?, limit: Int): String {
        val todos = repository.search(query, listName, limit)
        return todos.toJsonOrEmpty()
    }

    override suspend fun markDone(id: String): String {
        val todoId = id.toLongOrNull() ?: return invalidId()
        val todo = repository.markDone(todoId) ?: return "Error: Todo #$todoId was not found."
        return "Todo #$todoId was marked done.\n${Json.encodeToString(todo)}"
    }

    override suspend fun markUndone(id: String): String {
        val todoId = id.toLongOrNull() ?: return invalidId()
        val todo = repository.markUndone(todoId) ?: return "Error: Todo #$todoId was not found."
        return "Todo #$todoId was reopened.\n${Json.encodeToString(todo)}"
    }

    private fun List<TodoItem>.toJsonOrEmpty(): String =
        if (isEmpty()) "No todos found." else Json.encodeToString(this)

    private fun invalidId(): String = "Error: Todo ID must be a positive number."
}
