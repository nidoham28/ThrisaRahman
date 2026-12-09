package com.naira.assistant.tool.domain.callback

interface MemoryStore {
    suspend fun read(id: String): String
    suspend fun write(id: String, content: String, tags: List<String> = emptyList()): String
    suspend fun list(prefix: String? = null, limit: Int = 20): String
    suspend fun search(query: String, limit: Int = 10): String
    suspend fun update(id: String, content: String, tags: List<String>? = null): String
    suspend fun remove(id: String): String
}