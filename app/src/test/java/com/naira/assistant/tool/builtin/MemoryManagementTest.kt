package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.domain.ToolCall
import com.naira.assistant.tool.domain.callback.MemoryStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryManagementTest {

    @Test
    fun `memory actions are exposed through one tool and use the MemoryStore callback`() = runBlocking {
        val store = RecordingMemoryStore()
        val registry = ToolRegistry.default(store)

        assertEquals(listOf(MEMORY_MANAGEMENT_TOOL_NAME), registry.specs().map { it.name })

        val result = registry.invoke(
            ToolCall(
                id = "call-1",
                name = MEMORY_MANAGEMENT_TOOL_NAME,
                arguments = """{"action":"insert_memories","content":"Prefers concise answers","category":"preference","importance":4,"tags":["style"]}""",
            )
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
        val registry = ToolRegistry.default(store)

        val result = registry.invoke(
            ToolCall(
                id = "call-2",
                name = MEMORY_MANAGEMENT_TOOL_NAME,
                arguments = """{"action":"update_memories","id":2.5,"content":"Corrected fact"}""",
            )
        )

        assertTrue(result.startsWith("Error:"))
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
