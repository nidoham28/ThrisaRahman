package com.naira.assistant.ai.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySearchRankerTest {

    private fun memory(
        content: String,
        updatedAtMs: Long = 0,
        recordId: String = content.hashCode().toString(),
    ) = StoredMemory(
        recordId = recordId,
        namespace = "device",
        content = content,
        role = "user",
        createdAtMs = updatedAtMs,
        updatedAtMs = updatedAtMs,
    )

    @Test
    fun `rank returns keyword matches best first`() {
        val memories = listOf(
            memory("I prefer tea", updatedAtMs = 1),
            memory("I prefer tea with milk every morning", updatedAtMs = 2),
            memory("The weather is sunny", updatedAtMs = 3),
        )

        val ranked = MemorySearchRanker.rank("tea morning", memories, topK = 5)

        assertEquals(2, ranked.size)
        assertEquals("I prefer tea with milk every morning", ranked.first().content)
    }

    @Test
    fun `rank drops records with no keyword overlap`() {
        val memories = listOf(
            memory("My favorite color is blue", updatedAtMs = 1),
            memory("My dog is named Rex", updatedAtMs = 2),
        )

        val ranked = MemorySearchRanker.rank("favorite color", memories, topK = 5)

        assertEquals(listOf("My favorite color is blue"), ranked.map { it.content })
    }

    @Test
    fun `rank returns nothing for blank query or empty store`() {
        val memories = listOf(memory("something useful"))
        assertTrue(MemorySearchRanker.rank("   ", memories, topK = 5).isEmpty())
        assertTrue(MemorySearchRanker.rank("something", emptyList(), topK = 5).isEmpty())
    }

    @Test
    fun `rank respects topK and breaks ties toward newer memories`() {
        val older = memory("alpha beta", updatedAtMs = 1, recordId = "older")
        val newer = memory("alpha beta", updatedAtMs = 2, recordId = "newer")

        val ranked = MemorySearchRanker.rank("alpha", listOf(older, newer), topK = 1)

        assertEquals("newer", ranked.single().recordId)
    }

    @Test
    fun `rankScored keeps a positive BM25 score per match`() {
        val memories = listOf(
            memory("alpha beta", updatedAtMs = 1),
            memory("gamma delta", updatedAtMs = 2),
        )

        val scored = MemorySearchRanker.rankScored("alpha", memories, topK = 5)

        assertEquals(1, scored.size)
        assertTrue(scored.first().second > 0.0)
    }
}
