package com.naira.assistant.ai.memory

import ai.koog.agents.core.agent.FunctionalAIAgent
import ai.koog.agents.longtermmemory.feature.FailurePolicy
import ai.koog.agents.longtermmemory.feature.LongTermMemory
import ai.koog.agents.longtermmemory.retrieval.search.SimilaritySearchStrategy

/** Memory inputs for one agent run: the persistent store and the user scope to use. */
internal data class KoogMemoryRequest(
    val storage: SqliteMemoryStorage,
    val namespace: String,
)

/**
 * Installs Koog's `LongTermMemory` feature on the assistant's functional agent.
 *
 * - **Retrieval**: before every LLM/streaming call, the newest user message is searched
 *   against the store and matching memories are appended to the system message. Both
 *   policies are [FailurePolicy.LOG_AND_CONTINUE] — a memory failure must never break a
 *   chat turn.
 * - **Ingestion**: on agent completion the session messages are distilled into
 *   content-hashed records ([ConversationMemoryExtractor]), making re-ingestion of the
 *   conversation history idempotent.
 */
internal fun FunctionalAIAgent.FeatureContext.installConversationMemory(memory: KoogMemoryRequest) {
    install(LongTermMemory) {
        retrieval {
            storage = memory.storage
            namespace = memory.namespace
            searchStrategy = SimilaritySearchStrategy(topK = RETRIEVAL_TOP_K)
            promptAugmenter = MemoryPromptAugmenter()
            failurePolicy = FailurePolicy.LOG_AND_CONTINUE
        }
        ingestion {
            storage = memory.storage
            namespace = memory.namespace
            documentExtractor = ConversationMemoryExtractor()
            failurePolicy = FailurePolicy.LOG_AND_CONTINUE
        }
    }
}

private const val RETRIEVAL_TOP_K = 6
