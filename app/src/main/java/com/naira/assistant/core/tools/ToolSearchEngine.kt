package com.naira.assistant.core.tools

import kotlinx.serialization.json.JsonObject
import kotlin.math.sqrt

/** Lightweight BM25 search with optional precomputed cosine vectors. */
class ToolSearchEngine(
    private val tools: List<ToolDefinition>,
    private val semanticWeight: Double = 0.35,
) {
    // Keyword scoring lives in Bm25Index, which the skill catalog also uses, so a goal that
    // finds a tool and a goal that finds its skill are ranked by identical maths.
    private val index = Bm25Index(
        tools.map { tool ->
            val fields = tool.parameters["properties"] as? JsonObject
            Bm25Index.tokenize(
                listOf(tool.name, tool.description, fields?.keys.orEmpty().joinToString(" "),
                    tool.exampleIntents.joinToString(" ")).joinToString(" "),
            )
        },
    )

    fun search(query: String, topK: Int = 5, queryEmbedding: List<Float>? = null): List<ToolDefinition> {
        if (topK <= 0 || tools.isEmpty()) return emptyList()
        // Asking for at least as many results as there are tools means "the whole inventory".
        // Scoring would silently hide every tool whose wording does not overlap the query, which
        // would make a real capability unreachable, so no tool is ever filtered out here.
        if (topK >= tools.size) return tools
        val terms = Bm25Index.tokenize(query)
        val keywordScores = index.scores(terms)
        val semanticAvailable = queryEmbedding != null && queryEmbedding.isNotEmpty() &&
            tools.any { it.embeddings.isNotEmpty() }
        val vector = queryEmbedding
        return tools.mapIndexed { position, tool ->
            val bm25 = keywordScores.getOrElse(position) { 0.0 }
            val cosine = if (semanticAvailable && vector != null && tool.embeddings.isNotEmpty()) {
                cosine(vector, tool.embeddings)
            } else 0.0
            val score = if (semanticAvailable) bm25 + semanticWeight * cosine else bm25
            Triple(tool, score, position)
        }.asSequence()
            .filter { it.second > 0.0 }
            .sortedWith(compareByDescending<Triple<ToolDefinition, Double, Int>> { it.second }.thenBy { it.third })
            .take(topK)
            .map { it.first }
            .toList()
    }

    private fun cosine(left: List<Float>, right: List<Float>): Double {
        if (left.size != right.size || left.isEmpty()) return 0.0
        var dot = 0.0
        var leftNorm = 0.0
        var rightNorm = 0.0
        for (i in left.indices) {
            dot += left[i] * right[i]
            leftNorm += left[i] * left[i]
            rightNorm += right[i] * right[i]
        }
        return if (leftNorm == 0.0 || rightNorm == 0.0) 0.0 else dot / sqrt(leftNorm * rightNorm)
    }
}
