package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.callback.MemoryStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryManagementTest {

    @Test
    fun `memory actions are exposed through one tool and use the MemoryStore callback`() = runBlocking {
        val store = RecordingMemoryStore()

        assertEquals(
            setOf("read_memories", "insert_memories", "list_memories", "search_memories", "update_memories", "remove_memories", "merge_memories"),
            MemoryManagementAction.entries.map { it.name }.toSet(),
        )

        val result = executeMemoryManagement(
            MemoryManagementArgs(
                action = MemoryManagementAction.insert_memories,
                content = "Prefers concise answers",
                category = MemoryCategoryValue.preference,
                importance = 4,
                tags = listOf("style"),
            ),
            store,
        )

        assertEquals("inserted", result)
        assertEquals("Prefers concise answers", store.insertedContent)
        assertEquals("preference", store.insertedCategory)
        assertEquals(4, store.insertedImportance)
        assertEquals(listOf("style"), store.insertedTags)
    }

    @Test
    fun `memory action rejects fractional IDs before calling the store`() = runBlocking {
        val store = RecordingMemoryStore()
        val failure = runCatching {
            Json.decodeFromJsonElement(
                MemoryManagementArgs.serializer(),
                buildJsonObject {
                    put("action", "update_memories")
                    put("id", 2.5)
                    put("content", "Corrected fact")
                },
            )
        }

        assertTrue(failure.isFailure)
        assertFalse(store.updated)
    }

    private class RecordingMemoryStore : MemoryStore {
        var insertedContent: String? = null
        var insertedCategory: String? = null
        var insertedImportance: Int? = null
        var insertedTags: List<String>? = null
        var updated = false

        override suspend fun read(id: String): String = "read:$id"

        override suspend fun insert(
            content: String,
            category: String,
            importance: Int,
            tags: List<String>,
        ): String {
            insertedContent = content
            insertedCategory = category
            insertedImportance = importance
            insertedTags = tags
            return "inserted"
        }

        override suspend fun list(category: String?, limit: Int): String = "listed"

        override suspend fun search(
            query: String?,
            category: String?,
            tags: List<String>?,
            limit: Int,
        ): String = "searched"

        override suspend fun update(
            id: String,
            content: String,
            category: String?,
            importance: Int?,
            tags: List<String>?,
        ): String {
            updated = true
            return "updated"
        }

        override suspend fun remove(id: String, reason: String?): String = "removed"

        override suspend fun merge(
            ids: List<String>,
            mergedContent: String,
            category: String?,
            importance: Int?,
            tags: List<String>?,
        ): String = "merged"
    }
}
