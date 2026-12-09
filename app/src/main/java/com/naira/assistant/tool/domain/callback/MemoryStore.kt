package com.naira.assistant.tool.domain.callback

interface MemoryStore {
    suspend fun read(id: String): String

    suspend fun insert(
        content: String,
        category: String,
        importance: Int,
        tags: List<String>,
    ): String

    suspend fun list(category: String?, limit: Int): String

    suspend fun search(
        query: String?,
        category: String?,
        tags: List<String>?,
        limit: Int,
    ): String

    suspend fun update(
        id: String,
        content: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): String

    suspend fun remove(id: String, reason: String?): String

    suspend fun merge(
        ids: List<String>,
        mergedContent: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): String
}