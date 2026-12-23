package com.naira.assistant.ai.memory

import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.RequestMetaInfo
import ai.koog.prompt.message.ResponseMetaInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock

class ConversationMemoryExtractorTest {

    private val now = Clock.System.now()

    private fun userMessage(text: String) = Message.User(
        parts = listOf(MessagePart.Text(text)),
        metaInfo = RequestMetaInfo(now),
    )

    private fun assistantMessage(text: String) = Message.Assistant(
        parts = listOf(MessagePart.Text(text)),
        metaInfo = ResponseMetaInfo(now),
    )

    private fun systemMessage(text: String) = Message.System(
        parts = listOf(MessagePart.Text(text)),
        metaInfo = RequestMetaInfo(now),
    )

    @Test
    fun `stores user statements only and skips assistant acknowledgements`() = runTest {
        val extractor = ConversationMemoryExtractor()

        val records = extractor.extract(
            listOf(
                userMessage("My favorite color is blue"),
                assistantMessage("Noted, I will remember that your favorite color is blue."),
            ),
        )

        assertEquals(1, records.size)
        assertEquals("user", records.single().metadata[ConversationMemoryExtractor.METADATA_ROLE])
        assertTrue(!records.single().id.isNullOrBlank())
    }

    @Test
    fun `strips remember that directive prefix`() = runTest {
        val extractor = ConversationMemoryExtractor()

        val records = extractor.extract(
            listOf(userMessage("Remember that I'm from Bogura Bangladesh")),
        )

        assertEquals(1, records.size)
        assertEquals("I'm from Bogura Bangladesh", records.single().content)
    }

    @Test
    fun `strips polite directive prefixes`() {
        assertEquals(
            "my favorite number is 4",
            ConversationMemoryExtractor.normalizeContent("Please remember that my favorite number is 4."),
        )
        assertEquals(
            "I use dark mode",
            ConversationMemoryExtractor.normalizeContent("Can you keep in mind that I use dark mode?"),
        )
        assertEquals(
            "I work night shifts",
            ConversationMemoryExtractor.normalizeContent("Don't forget that I work night shifts"),
        )
        assertEquals(
            "I prefer short answers",
            ConversationMemoryExtractor.normalizeContent("Note: I prefer short answers"),
        )
    }

    @Test
    fun `re-ingesting identical text produces identical ids`() = runTest {
        val extractor = ConversationMemoryExtractor()
        val messages = listOf(userMessage("My favorite color is blue"))

        val first = extractor.extract(messages)
        val second = extractor.extract(messages)

        assertEquals(first.single().id, second.single().id)
    }

    @Test
    fun `different text produces different ids`() {
        val a = ConversationMemoryExtractor.recordId("user", "My favorite color is blue")
        val b = ConversationMemoryExtractor.recordId("user", "My favorite color is green")

        assertNotEquals(a, b)
    }

    @Test
    fun `same text from different roles produces different ids`() {
        val user = ConversationMemoryExtractor.recordId("user", "same sentence here")
        val assistant = ConversationMemoryExtractor.recordId("assistant", "same sentence here")

        assertNotEquals(user, assistant)
    }

    @Test
    fun `skips system messages and very short replies`() = runTest {
        val extractor = ConversationMemoryExtractor()

        val records = extractor.extract(
            listOf(
                systemMessage("You are a helpful assistant and must follow instructions."),
                userMessage("ok"),
                assistantMessage("Sure!"),
                userMessage("Remember that my favorite color is blue."),
            ),
        )

        assertEquals(1, records.size)
        assertEquals("my favorite color is blue", records.single().content)
    }

    @Test
    fun `truncates very long messages`() = runTest {
        val extractor = ConversationMemoryExtractor()
        val longText = "a".repeat(ConversationMemoryExtractor.MAX_CONTENT_CHARS + 500)

        val records = extractor.extract(listOf(userMessage(longText)))

        assertEquals(ConversationMemoryExtractor.MAX_CONTENT_CHARS, records.single().content.length)
    }
}
