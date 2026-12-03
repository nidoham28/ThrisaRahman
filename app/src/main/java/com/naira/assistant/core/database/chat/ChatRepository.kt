package com.naira.assistant.core.database.chat

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository for persisted chat history shown on the Recent chats screen.
 *
 * The implementation is local-only ([SqliteChatDatabase]): conversation text
 * is private and is never uploaded by this layer.
 */
interface ChatRepository {

    /**
     * Appends messages to [sessionId], creating the session implicitly.
     *
     * No-op when [messages] is empty — the caller may pass a turn that produced
     * nothing (for example a cancelled request) without special-casing.
     */
    suspend fun append(sessionId: String, messages: List<ChatMessage>)

    /** All stored messages for a conversation, oldest first. */
    suspend fun getSession(sessionId: String): List<ChatMessage>

    suspend fun deleteSession(sessionId: String): Int

    suspend fun clearAll(): Int

    /**
     * Real-time observable conversation summaries, newest first, so the Recent
     * list reacts to new turns without manual refreshes.
     */
    fun observeSessions(): StateFlow<List<ChatSession>>
}
