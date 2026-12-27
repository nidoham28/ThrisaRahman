package com.naira.assistant.tool.util

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.name
import com.naira.assistant.util.Bm25Index

/** Lightweight BM25 search over registered tool names, descriptions, and argument names. */
class ToolSearchEngine(
    private val tools: List<ToolDefinition>,
) {
    private val index = Bm25Index(
        tools.map { tool ->
            val argumentNames = tool.function.parameters.properties.keys.joinToString(" ")
            Bm25Index.tokenize(
                listOf(tool.name, tool.description, argumentNames).joinToString(" "),
            )
        },
    )

    fun search(query: String, topK: Int = 5): List<ToolDefinition> {
        if (topK <= 0 || tools.isEmpty()) return emptyList()
        if (topK >= tools.size) return tools
        val terms = Bm25Index.tokenize(query)
        val keywordScores = index.scores(terms)
        return tools.mapIndexed { position, tool ->
            val bm25 = keywordScores.getOrElse(position) { 0.0 }
            Triple(tool, bm25, position)
        }.asSequence()
            .filter { it.second > 0.0 }
            .sortedWith(compareByDescending<Triple<ToolDefinition, Double, Int>> { it.second }.thenBy { it.third })
            .take(topK)
            .map { it.first }
            .toList()
    }
}
