package com.naira.assistant.tool.database

import com.naira.assistant.core.database.memory.MemoryItem
import com.naira.assistant.core.database.memory.MemoryRepository
import com.naira.assistant.tool.domain.callback.MemoryStore
import kotlinx.serialization.json.Json

class SupabaseMemoryStore(
    private val repository: MemoryRepository,
) : MemoryStore {

    override suspend fun read(id: String): String {
        val memory = repository.getById(id.toLongOrNull() ?: return invalidId())
            ?: return "Error: Memory #$id was not found."
        return Json.encodeToString(memory)
    }

    override suspend fun insert(
        content: String,
        category: String,
        importance: Int,
        tags: List<String>,
    ): String {
        val memory = repository.insert(
            content = content,
            category = category,
            importance = importance,
            tags = tags,
            source = "ai_tool",
        )
        return "Memory #${memory.id} successfully saved.\n${Json.encodeToString(memory)}"
    }

    override suspend fun list(category: String?, limit: Int): String {
        val memories = repository.getAll(category = category, limit = limit)
        return memories.toJsonOrEmpty()
    }

    override suspend fun search(
        query: String?,
        category: String?,
        tags: List<String>?,
        limit: Int,
    ): String {
        val memories = repository.search(
            query = query,
            category = category,
            limit = limit,
            tags = tags,
        )
        return memories.toJsonOrEmpty()
    }

    override suspend fun update(
        id: String,
        content: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): String {
        val memoryId = id.toLongOrNull() ?: return invalidId()
        val memory = repository.update(
            id = memoryId,
            content = content,
            category = category,
            importance = importance,
            tags = tags,
        ) ?: return "Error: Memory #$memoryId was not found."
        return "Memory #$memoryId successfully updated.\n${Json.encodeToString(memory)}"
    }

    override suspend fun remove(id: String, reason: String?): String {
        val memoryId = id.toLongOrNull() ?: return invalidId()
        if (!repository.remove(memoryId)) return "Error: Memory #$memoryId was not found."
        return buildString {
            append("Memory #$memoryId was successfully removed.")
            if (!reason.isNullOrBlank()) append("\nReason: $reason")
        }
    }

    override suspend fun merge(
        ids: List<String>,
        mergedContent: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): String {
        val memoryIds = ids.map { it.toLongOrNull() ?: return invalidId() }
        val memory = repository.merge(
            ids = memoryIds,
            mergedContent = mergedContent,
            category = category,
            importance = importance,
            tags = tags,
        )
        return "Memories ${memoryIds.joinToString()} were merged into #${memory.id}.\n${Json.encodeToString(memory)}"
    }

    private fun List<MemoryItem>.toJsonOrEmpty(): String =
        if (isEmpty()) "No memories found." else Json.encodeToString(this)

    private fun invalidId(): String = "Error: Memory ID must be a positive number."
}
