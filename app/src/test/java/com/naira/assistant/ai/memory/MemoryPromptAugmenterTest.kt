package com.naira.assistant.ai.memory

import ai.koog.agents.longtermmemory.model.MemoryRecord
import ai.koog.prompt.Prompt
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.RequestMetaInfo
import ai.koog.rag.base.TextDocument
import ai.koog.rag.base.storage.search.Score
import ai.koog.rag.base.storage.search.ScoreMetric
import ai.koog.rag.base.storage.search.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock

class MemoryPromptAugmenterTest {

    private val prompt = Prompt(
        messages = listOf(
            Message.System(
                parts = listOf(MessagePart.Text("You are helpful.")),
                metaInfo = RequestMetaInfo(Clock.System.now()),
            ),
            Message.User(
                parts = listOf(MessagePart.Text("What is my favorite color?")),
                metaInfo = RequestMetaInfo(Clock.System.now()),
            ),
        ),
        id = "test",
    )

    private fun result(content: String) = SearchResult<TextDocument>(
        document = MemoryRecord(content = content),
        score = Score(1.0, ScoreMetric.BM25),
    )

    @Test
    fun `appends one memory block to the system message`() {
        val augmented = MemoryPromptAugmenter().augment(prompt, listOf(result("My favorite color is blue")))

        val system = augmented.messages.first() as Message.System
        assertEquals(2, system.parts.size)
        assertTrue(system.parts.last().text.contains("My favorite color is blue"))
        assertTrue(system.parts.last().text.startsWith(MemoryPromptAugmenter.BLOCK_OPEN))
        assertTrue(system.parts.last().text.endsWith(MemoryPromptAugmenter.BLOCK_CLOSE))
        // The original system instruction is preserved.
        assertEquals("You are helpful.", system.parts.first().text)
    }

    @Test
    fun `augmenting twice keeps a single memory block`() {
        val augmenter = MemoryPromptAugmenter()
        val once = augmenter.augment(prompt, listOf(result("My favorite color is blue")))
        val twice = augmenter.augment(once, listOf(result("My favorite color is blue")))

        val system = twice.messages.first() as Message.System
        assertEquals(2, system.parts.size)
        assertEquals(1, system.parts.count { it.text.startsWith(MemoryPromptAugmenter.BLOCK_OPEN) })
    }

    @Test
    fun `replaces stale context with fresh context`() {
        val augmenter = MemoryPromptAugmenter()
        val previous = augmenter.augment(prompt, listOf(result("old memory")))
        val refreshed = augmenter.augment(previous, listOf(result("new memory")))

        val text = refreshed.messages.first().textContent()
        assertTrue(text.contains("new memory"))
        assertFalse(text.contains("old memory"))
    }

    @Test
    fun `strips its block when retrieval returns nothing`() {
        val augmenter = MemoryPromptAugmenter()
        val previous = augmenter.augment(prompt, listOf(result("old memory")))
        val cleared = augmenter.augment(previous, emptyList())

        val system = cleared.messages.first() as Message.System
        assertEquals(1, system.parts.size)
        assertEquals("You are helpful.", system.parts.first().text)
    }

    @Test
    fun `returns prompt unchanged when there is no context or no system message`() {
        val augmenter = MemoryPromptAugmenter()
        assertSame(prompt, augmenter.augment(prompt, emptyList()))

        val noSystem = Prompt(
            messages = listOf(prompt.messages.last()),
            id = "no-system",
        )
        assertSame(noSystem, augmenter.augment(noSystem, listOf(result("x"))))
    }

    @Test
    fun `caps the injected context`() {
        val huge = result("word".repeat(MemoryPromptAugmenter.MAX_CONTEXT_CHARS))
        val augmented = MemoryPromptAugmenter().augment(prompt, listOf(huge))

        val block = (augmented.messages.first() as Message.System).parts.last().text
        assertTrue(block.length <= MemoryPromptAugmenter.MAX_CONTEXT_CHARS + 200)
    }

    @Test
    fun `deduplicates near-identical retrieved memories`() {
        val augmented = MemoryPromptAugmenter().augment(
            prompt,
            listOf(
                result("I'm from Bogura Bangladesh"),
                result("Remember that I'm from Bogura Bangladesh"),
            ),
        )

        val block = (augmented.messages.first() as Message.System).parts.last().text
        assertEquals(1, block.lines().count { it.startsWith("- ") })
    }

    @Test
    fun `keeps each memory snippet compact`() {
        val longNote = result("x".repeat(MemoryPromptAugmenter.MAX_CONTEXT_CHARS))
        val augmented = MemoryPromptAugmenter().augment(prompt, listOf(longNote))

        val block = (augmented.messages.first() as Message.System).parts.last().text
        val bullet = block.lines().first { it.startsWith("- ") }
        assertTrue(bullet.length <= 220)
    }
}
