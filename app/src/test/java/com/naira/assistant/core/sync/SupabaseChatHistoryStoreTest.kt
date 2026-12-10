package com.naira.assistant.core.sync

import com.naira.assistant.core.database.chat.ChatAuthor
import com.naira.assistant.core.database.chat.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class SupabaseChatHistoryStoreTest {
    @Test
    fun chatMessageMapsBothIdsAndMessageFieldsToSupabaseRow() {
        val message = ChatMessage(
            uuid = "f51138a0-3621-4c54-9f2c-4ccbfc00351a",
            sessionId = "b085dd17-e298-4f4d-b13b-096f96c9b8cb",
            author = ChatAuthor.USER,
            text = "Hello",
            createdAt = 1234L,
        )

        assertEquals(
            mapOf(
                "user_id" to "a2d3989c-391b-4b79-8f83-52213945e634",
                "conversation_id" to "b085dd17-e298-4f4d-b13b-096f96c9b8cb",
                "message_id" to "f51138a0-3621-4c54-9f2c-4ccbfc00351a",
                "author" to "USER",
                "text" to "Hello",
                "created_at" to 1234L,
            ),
            message.toSupabaseRow(
                userId = "a2d3989c-391b-4b79-8f83-52213945e634",
                conversationId = message.sessionId,
            ),
        )
    }
}
