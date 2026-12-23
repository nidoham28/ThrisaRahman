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
 * Only user statements are remembered — assistant replies are responses and
 * acknowledgements ("Got it — I've saved that…"), not facts about the user. Directive
 * phrasing ("Remember that …", "Please note …") is stripped so the stored note is the
 * user's actual fact, and plain questions are skipped because they are not facts.
 */
internal class ConversationMemoryExtractor : DocumentExtractor {

    override suspend fun extract(messages: List<Message>): List<TextDocument> = messages.mapNotNull(::extractOrNull)

    private fun extractOrNull(message: Message): TextDocument? {
        if (message.role != Message.Role.User) return null
        val raw = message.parts
            .filterIsInstance<MessagePart.Text>()
            .joinToString(separator = "\n") { it.text }
            .trim()
        if (raw.isEmpty()) return null

        val collapsed = collapseWhitespace(raw)
        val isQuestion = collapsed.endsWith("?") || collapsed.endsWith("؟")
        if (isQuestion && !DIRECTIVE_PREFIX.containsMatchIn(collapsed)) return null

        val content = normalizeContent(raw)
        if (content.length < MIN_CONTENT_CHARS) return null
        val role = message.role.name.lowercase()
        return MemoryRecord(
            content = content,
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
        const val MIN_CONTENT_CHARS = 6
        const val MAX_CONTENT_CHARS = 300

        private const val MAX_PREFIX_STRIPS = 3

        private val WHITESPACE = Regex("\\s+")

        /**
         * Matches leading "remember that …" style requests, with optional polite lead-ins
         * ("please", "can you", "I want you to"). Only the directive is matched; the fact
         * that follows is kept verbatim.
         */
        private val DIRECTIVE_PREFIX = Regex(
            """^\s*(?:(?:please|kindly)\s+)?(?:(?:can|could|would|will)\s+you\s+)?(?:(?:i\s+(?:want|need|would\s+like)\s+you\s+to\s+)|(?:i'?d\s+like\s+you\s+to\s+))?(?:(?:remember|note|save|store|keep\s+in\s+mind|don'?t\s+forget|do\s+not\s+forget|don'?t\s+let\s+me\s+forget)\b(?:\s+(?:that|this|of\s+this|it))?|make\s+a\s+note\b(?:\s+(?:that|of\s+this))?)\s*[:,\-–—]?\s*""",
            RegexOption.IGNORE_CASE,
        )

        private fun collapseWhitespace(raw: String): String = raw.replace(WHITESPACE, " ").trim()

        /**
         * Cleans a user message into a concise memory note: collapses whitespace, drops
         * directive prefixes such as "Remember that" / "Please note", trims trailing
         * punctuation and caps the length.
         */
        fun normalizeContent(raw: String): String {
            var text = collapseWhitespace(raw)
            for (pass in 0 until MAX_PREFIX_STRIPS) {
                val stripped = DIRECTIVE_PREFIX.replace(text, "").trim()
                if (stripped == text) break
                text = stripped
            }
            text = text.trimEnd('.', ',', ';', '!', '?', '؟', ' ')
            return text.take(MAX_CONTENT_CHARS).trim()
        }

        /** Stable, content-derived record id; identical text always maps to the same id. */
        fun recordId(role: String, content: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$role\n$content".toByteArray(Charsets.UTF_8))
            return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }.take(32)
        }
    }
}
