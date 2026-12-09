package com.naira.assistant.tool.domain.callback

interface TodoStore {
    suspend fun read(id: String): String
    suspend fun create(title: String, notes: String, dueAtMs: Long, priority: String, tags: List<String>, listName: String): String
    suspend fun update(id: String, title: String?, notes: String?, done: Boolean?, dueAtMs: Long?, priority: String?, tags: List<String>?, listName: String?): String
    suspend fun delete(id: String): String
    suspend fun list(done: Boolean?, priority: String?, listName: String?, limit: Int): String
    suspend fun search(query: String, listName: String?, limit: Int): String
    suspend fun markDone(id: String): String
    suspend fun markUndone(id: String): String
}
