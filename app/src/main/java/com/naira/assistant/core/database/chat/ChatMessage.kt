package com.naira.assistant.core.database.chat

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Who authored a persisted chat message.
 *
 * Persisted by [name] rather than ordinal so a future enum reorder cannot
 * silently relabel rows that are already on disk.
 */
enum class ChatAuthor {
    USER,
    ASSISTANT,
    ;

    companion object {
        fun fromRaw(raw: String?): ChatAuthor =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: USER
    }
}

/**
 * One persisted chat bubble, used to restore a conversation from Recent.
 *
 * Only the text is stored. Attachments and tool-call transcripts are
 * intentionally not restored: the underlying image grants are transient and
 * re-running tools on restore would repeat side effects.
 *
 * @property id Auto-increment row id, used only for local ordering/debug.
 * @property uuid Stable identifier for the row.
 * @property sessionId Groups messages into one conversation.
 * @property author Who wrote it ([ChatAuthor]).
 * @property text The bubble text.
 * @property createdAt Timestamp in milliseconds when the message was stored.
 */
@Serializable
data class ChatMessage(
    val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val author: ChatAuthor,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * A conversation summary shown on the Recent chats screen.
 *
 * Derived from the messages that share [id]; never stored separately, so the
 * list can never drift from the messages it summarizes.
 *
 * @property id The `sessionId` this summary covers.
 * @property title First user message, shortened — the conversation's label.
 * @property preview Most recent message, shortened.
 * @property messageCount Number of stored bubbles in the conversation.
 * @property updatedAt Timestamp of the newest message, used for sorting.
 */
data class ChatSession(
    val id: String,
    val title: String,
    val preview: String,
    val messageCount: Int,
    val updatedAt: Long,
)
