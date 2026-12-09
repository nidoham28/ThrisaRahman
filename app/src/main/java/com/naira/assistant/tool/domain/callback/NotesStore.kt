package com.naira.assistant.tool.domain.callback

interface NotesStore {
    suspend fun read(id: String): String

    suspend fun create(
        title: String,
        content: String,
        tags: List<String>,
        pinned: Boolean,
        color: String,
    ): String

    suspend fun update(
        id: String,
        title: String?,
        content: String?,
        tags: List<String>?,
        pinned: Boolean?,
        color: String?,
    ): String

    suspend fun delete(id: String): String

    suspend fun list(pinned: Boolean?, limit: Int): String

    suspend fun search(query: String, tags: String?, limit: Int): String
}
