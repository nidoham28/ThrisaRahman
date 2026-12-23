package com.naira.assistant.ai.memory

import ai.koog.agents.longtermmemory.ingestion.extraction.DocumentExtractor
import ai.koog.agents.longtermmemory.model.MemoryRecord
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.rag.base.TextDocument
import java.security.MessageDigest

/**
 * Turns an agent session's messages into long-term memory records.
 *
 * Koog ingestion feeds the whole accumulated session prompt to the extractor on agent
 * completion, and this app starts a fresh agent per chat turn with the full history, so
 * every turn would re-store the entire conversation. Records therefore use a stable id
 * (role + content hash): re-ingestion of unchanged text writes nothing new, while a
 * genuinely new sentence still lands.
 *
 * Only plain user/assistant text is kept — system instructions, tool results and
 * attachment-only turns are skipped, and very short replies (greetings, "ok") are not
 * worth remembering.
 */
internal class ConversationMemoryExtractor : DocumentExtractor {

    override suspend fun extract(messages: List<Message>): List<TextDocument> = messages.mapNotNull(::extractOrNull)

    private fun extractOrNull(message: Message): TextDocument? {
        if (message.role != Message.Role.User && message.role != Message.Role.Assistant) return null
        val content = message.parts
            .filterIsInstance<MessagePart.Text>()
            .joinToString(separator = "\n") { it.text }
            .trim()
        if (content.length < MIN_CONTENT_CHARS) return null
        val role = message.role.name.lowercase()
        return MemoryRecord(
            content = content.take(MAX_CONTENT_CHARS),
            id = recordId(role, content),
            metadata = mapOf(
                METADATA_ROLE to role,
                METADATA_TIMESTAMP to message.metaInfo.timestamp.toEpochMilliseconds(),
            ),
        )
    }

    companion object {
        const val METADATA_ROLE = "role"
        const val METADATA_TIMESTAMP = "timestampMs"
        const val MIN_CONTENT_CHARS = 16
        const val MAX_CONTENT_CHARS = 4_000

        /** Stable, content-derived record id; identical text always maps to the same id. */
        fun recordId(role: String, content: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$role\n$content".toByteArray(Charsets.UTF_8))
            return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }.take(32)
        }
    }
}
