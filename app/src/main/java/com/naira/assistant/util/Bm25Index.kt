package com.naira.assistant.util

import kotlin.math.ln

/**
 * Keyword scoring shared by everything the model searches by goal.
 *
 * Both [com.naira.assistant.tool.util.ToolSearchEngine] (app tools) and [com.naira.assistant.core.tools.skill.SkillCatalog]
 * (skills) rank documents with the same BM25 maths, so a query that finds a tool also finds the
 * skill that explains how to use it. Keeping one implementation means the two search paths can
 * never drift into ranking the same wording differently.
 *
 * Documents are token lists, so callers decide what text represents an entry.
 */
internal class Bm25Index(documents: List<List<String>>) {

    private val documents: List<List<String>> = documents
    private val total = documents.size
    private val averageLength = documents.map { it.size }.average().takeIf { it > 0 } ?: 1.0
    private val documentFrequency = documents.flatMap { it.toSet() }.groupingBy { it }.eachCount()

    /** True when the index holds nothing to score. */
    val isEmpty: Boolean get() = total == 0

    /** Number of indexed documents. */
    val size: Int get() = total

    /**
     * Returns one BM25 score per document, in index order.
     *
     * A document that shares no term with [terms] scores `0.0`, so callers may treat any
     * positive score as a real keyword match.
     */
    fun scores(terms: List<String>): List<Double> {
        if (total == 0) return emptyList()
        val distinctTerms = terms.distinct()
        return documents.map { document ->
            if (distinctTerms.isEmpty()) 0.0 else {
                val frequencies = document.groupingBy { it }.eachCount()
                distinctTerms.sumOf { term ->
                    val frequency = frequencies[term] ?: 0
                    if (frequency == 0) 0.0 else {
                        val df = documentFrequency[term] ?: 0
                        val idf = ln(1.0 + (total - df + 0.5) / (df + 0.5))
                        val denominator =
                            frequency + 1.2 * (1.0 - 0.75 + 0.75 * document.size / averageLength)
                        idf * frequency * 2.2 / denominator
                    }
                }
            }
        }
    }

    companion object {
        /** Splits text into lowercase letter/number tokens; the one tokenizer both indexes use. */
        fun tokenize(text: String): List<String> = Regex("[\\p{L}\\p{N}_]+")
            .findAll(text.lowercase())
            .map { it.value }
            .toList()
    }
}
