package com.naira.assistant.ai.memory

import com.naira.assistant.util.Bm25Index

/**
 * Ranks stored memories against a free-text query with the shared BM25 maths.
 *
 * Long-term memory retrieval has no vector embeddings on device, so relevance is keyword
 * based — the same tokenizer and scoring the tool and skill catalogs use, keeping ranking
 * behavior consistent across everything the model searches.
 *
 * Pure Kotlin so it is unit testable without an Android SQLite dependency.
 */
internal object MemorySearchRanker {

    /**
     * Returns the memories that share at least one keyword with [query], best first,
     * limited to [topK]. Records with no term overlap (score `0.0`) are dropped, so an
     * unrelated query returns nothing instead of the first [topK] rows.
     *
     * Ties are broken by the newer [StoredMemory.updatedAtMs] so fresh memories win.
     */
    fun rank(query: String, memories: List<StoredMemory>, topK: Int): List<StoredMemory> =
        rankScored(query, memories, topK).map { it.first }

    /** Same as [rank] but keeps the BM25 score alongside each memory. */
    fun rankScored(query: String, memories: List<StoredMemory>, topK: Int): List<Pair<StoredMemory, Double>> {
        val terms = Bm25Index.tokenize(query)
        if (terms.isEmpty() || memories.isEmpty() || topK <= 0) return emptyList()

        val documents = memories.map { Bm25Index.tokenize(it.content) }
        val scores = Bm25Index(documents).scores(terms)

        return memories.asSequence()
            .zip(scores.asSequence())
            .filter { (_, score) -> score > 0.0 }
            .sortedWith(
                compareByDescending<Pair<StoredMemory, Double>> { (_, score) -> score }
                    .thenByDescending { (memory, _) -> memory.updatedAtMs },
            )
            .take(topK)
            .toList()
    }
}
