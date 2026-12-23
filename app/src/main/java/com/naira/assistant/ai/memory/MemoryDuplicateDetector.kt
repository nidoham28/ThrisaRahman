package com.naira.assistant.ai.memory

import com.naira.assistant.util.Bm25Index

/**
 * Detects when two memory notes say the same thing, so the store does not keep
 * near-duplicate cards for one fact.
 *
 * The model often restates a fact the user already told it ("Remember that my favorite
 * number is 4" vs "Got it — I've saved that your favorite number is 4"), so exact content
 * hashing alone is not enough. Comparison is on meaningful tokens (filler words such as
 * "remember", "my", "saved", "noted" are ignored) using Jaccard similarity, plus subset
 * containment for short notes.
 *
 * Pure Kotlin so it is unit testable without Android SQLite.
 */
internal object MemoryDuplicateDetector {

    private const val MIN_SIMILARITY = 0.6

    /** Words that carry no fact by themselves and appear in both statements and acknowledgements. */
    private val STOP_WORDS = setOf(
        "a", "an", "the", "and", "or", "but", "is", "are", "was", "were", "be", "been", "being", "am",
        "i", "im", "m", "me", "my", "mine", "you", "your", "yours", "re", "ve", "ll", "d", "t", "s",
        "it", "its", "that", "this", "these", "those", "there",
        "to", "of", "in", "on", "at", "for", "with", "about", "from", "as", "by", "so", "then", "than",
        "into", "onto", "also", "just", "now", "very", "really",
        "have", "has", "had", "do", "does", "did", "can", "could", "would", "should", "may", "might",
        "must", "will", "ill",
        "remember", "remembering", "note", "noted", "save", "saved", "saves", "keep", "keeping", "kept",
        "got", "get", "please", "thanks", "thank", "ok", "okay", "yes", "sure",
    )

    /** Lowercased, whitespace-collapsed text for exact comparisons. */
    fun normalize(content: String): String =
        content.lowercase().trim().replace(Regex("\\s+"), " ")

    /** Meaningful tokens used for similarity; empty when the text is only filler. */
    fun tokens(content: String): Set<String> =
        Bm25Index.tokenize(content).filterNot { it in STOP_WORDS }.toSet()

    fun isDuplicate(first: String, second: String): Boolean {
        if (normalize(first) == normalize(second)) return true
        val left = tokens(first)
        val right = tokens(second)
        if (left.isEmpty() || right.isEmpty()) return false

        val intersection = left.count { it in right }
        if (intersection == 0) return false
        val union = left.size + right.size - intersection
        val similarity = intersection.toDouble() / union
        if (similarity >= MIN_SIMILARITY) return true

        // A short fact fully contained in a longer note is the same detail.
        val smaller = minOf(left.size, right.size)
        return smaller >= 2 && intersection == smaller
    }
}
