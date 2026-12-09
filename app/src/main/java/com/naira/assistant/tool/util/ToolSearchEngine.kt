package com.naira.assistant.tool.util

import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.util.Bm25Index
import com.naira.assistant.util.JsonObject

/** Lightweight BM25 search over registered tool names, descriptions, and argument names. */
class ToolSearchEngine(
    private val tools: List<ToolSpec>,
) {
    // Keyword scoring lives in Bm25Index, which the skill catalog also uses, so a goal that
    // finds a tool and a goal that finds its skill are ranked by identical maths.
    private val index = Bm25Index(
        tools.map { tool ->
            val fields = tool.parameters.getValue("properties") as? JsonObject
            Bm25Index.tokenize(
                listOf(tool.name, tool.description, fields?.keys.orEmpty().joinToString(" "))
                    .joinToString(" "),
            )
        },
    )

    fun search(query: String, topK: Int = 5): List<ToolSpec> {
        if (topK <= 0 || tools.isEmpty()) return emptyList()
        // Asking for at least as many results as there are tools means "the whole inventory".
        // Scoring would silently hide every tool whose wording does not overlap the query, which
        // would make a real capability unreachable, so no tool is ever filtered out here.
        if (topK >= tools.size) return tools
        val terms = Bm25Index.tokenize(query)
        val keywordScores = index.scores(terms)
        return tools.mapIndexed { position, tool ->
            val bm25 = keywordScores.getOrElse(position) { 0.0 }
            Triple(tool, bm25, position)
        }.asSequence()
            .filter { it.second > 0.0 }
            .sortedWith(compareByDescending<Triple<ToolSpec, Double, Int>> { it.second }.thenBy { it.third })
            .take(topK)
            .map { it.first }
            .toList()
    }
}
