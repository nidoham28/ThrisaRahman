package com.naira.assistant.ai.memory

import ai.koog.agents.longtermmemory.retrieval.augmentation.PromptAugmenter
import ai.koog.prompt.Prompt
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.rag.base.TextDocument
import ai.koog.rag.base.storage.search.SearchResult

/**
 * Koog [PromptAugmenter] that injects matching memories as a single `<long_term_memory>`
 * block at the end of the system message.
 *
 * Koog's retrieval interceptor runs before every LLM call of a multi-step agent run and
 * keeps the augmented prompt in the session, so the stock
 * `SystemPromptAugmenter` would append another memory block on every step. This
 * augmenter strips its own previous block first, keeping exactly one copy in the prompt.
 *
 * The injected block is capped at [MAX_CONTEXT_CHARS] and each note at [MAX_SNIPPET_CHARS]
 * so a handful of long memories cannot crowd out the user's actual request.
 */
internal class MemoryPromptAugmenter : PromptAugmenter {

    override fun augment(
        originalPrompt: Prompt,
        relevantContext: List<SearchResult<TextDocument>>,
    ): Prompt {
        val systemIndex = originalPrompt.messages.indexOfFirst { it is Message.System }
        if (systemIndex < 0) return originalPrompt
        val system = originalPrompt.messages[systemIndex] as Message.System
        val baseParts = system.parts.filterNot { it.text.startsWith(BLOCK_OPEN) }
        if (relevantContext.isEmpty()) {
            if (baseParts.size == system.parts.size) return originalPrompt
            return originalPrompt.withSystemParts(systemIndex, system, baseParts)
        }

        val block = buildBlock(relevantContext)
        if (block.isBlank()) return originalPrompt
        return originalPrompt.withSystemParts(
            systemIndex,
            system,
            baseParts + MessagePart.Text(block),
        )
    }

    private fun buildBlock(relevantContext: List<SearchResult<TextDocument>>): String = buildString {
        appendLine(BLOCK_OPEN)
        appendLine("Possible facts remembered from earlier chats; use only if relevant.")
        var used = length
        val seen = mutableListOf<String>()
        for (result in relevantContext) {
            val content = collapseWhitespace(result.document.content)
            if (content.isEmpty()) continue
            if (seen.any { MemoryDuplicateDetector.isDuplicate(it, content) }) continue
            val remaining = MAX_CONTEXT_CHARS - used
            if (remaining <= MIN_REMAINING_CHARS) break
            val line = "- " + content.take(minOf(MAX_SNIPPET_CHARS, remaining))
            appendLine(line)
            used += line.length
            seen += content
        }
        append(BLOCK_CLOSE)
    }

    private fun collapseWhitespace(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()

    private fun Prompt.withSystemParts(
        systemIndex: Int,
        original: Message.System,
        parts: List<MessagePart.Text>,
    ): Prompt = withMessages { messages ->
        messages.toMutableList().also { it[systemIndex] = original.copy(parts = parts) }
    }

    companion object {
        const val BLOCK_OPEN = "<long_term_memory>"
        const val BLOCK_CLOSE = "</long_term_memory>"
        const val MAX_CONTEXT_CHARS = 800
        private const val MAX_SNIPPET_CHARS = 200
        private const val MIN_REMAINING_CHARS = 40
    }
}
