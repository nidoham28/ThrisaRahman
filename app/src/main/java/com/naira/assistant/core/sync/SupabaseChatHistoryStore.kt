package com.naira.assistant.core.sync

import com.naira.assistant.core.database.chat.ChatMessage
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseConfig
import com.naira.assistant.core.service.SupabaseRestClient
import java.util.UUID

internal class SupabaseChatHistoryStore(
    private val authService: SupabaseAuthService = SupabaseAuthService(),
    private val rest: SupabaseRestClient = SupabaseRestClient(),
) {
    suspend fun append(conversationId: String, messages: List<ChatMessage>): Boolean {
        if (messages.isEmpty()) return true
        if (!SupabaseConfig.isConfigured) return false
        val userId = authService.currentUser()?.uid ?: return false
        val normalizedConversationId = UUID.fromString(conversationId).toString()
        require(messages.all { it.sessionId == conversationId }) {
            "All messages must belong to the conversation being stored."
        }

        val updatedAt = messages.maxOf(ChatMessage::createdAt)
        rest.upsert(
            table = "conversations",
            rows = listOf(
                mapOf(
                    "user_id" to userId,
                    "conversation_id" to normalizedConversationId,
                    "updated_at" to updatedAt,
                ),
            ),
            onConflict = "user_id,conversation_id",
        )
        rest.upsert(
            table = "chat_history",
            rows = messages.map { it.toSupabaseRow(userId, normalizedConversationId) },
            onConflict = "user_id,message_id",
        )
        return true
    }

    suspend fun delete(conversationId: String): Boolean {
        if (!SupabaseConfig.isConfigured) return false
        val userId = authService.currentUser()?.uid ?: return false
        val normalizedConversationId = UUID.fromString(conversationId).toString()
        rest.delete(
            table = "conversations",
            filter = "user_id=eq.$userId&conversation_id=eq.$normalizedConversationId",
        )
        return true
    }
}

internal fun ChatMessage.toSupabaseRow(
    userId: String,
    conversationId: String,
): Map<String, Any?> = mapOf(
    "user_id" to userId,
    "conversation_id" to conversationId,
    "message_id" to UUID.fromString(uuid).toString(),
    "author" to author.name,
    "text" to text,
    "created_at" to createdAt,
)
