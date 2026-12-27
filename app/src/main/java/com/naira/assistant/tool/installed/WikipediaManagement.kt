package com.naira.assistant.tool.installed

import com.naira.assistant.core.tools.executor.WikipediaToolExecutor
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Wikipedia search and article reading as independent tools. */
object WikipediaManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "search_wikipedia",
            description = "Searches Wikipedia for matching articles and returns summaries. Use when the user wants to find a Wikipedia article or verify a factual topic. Do not use to search the general web or edit Wikipedia.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Topic or article terms to search for."),
                    "language" to ToolProperty("string", "Wikipedia language code, such as en or bn."),
                    "limit" to ToolProperty("integer", "Maximum number of matching articles (1-10; default 5)."),
                ),
                required = listOf("query"),
            ),
            parallelizable = true,
            execute = { args, _ ->
                ToolResults.fromJson(WikipediaToolExecutor.search(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "read_wikipedia_article",
            description = "Reads a bounded plain-text extract of a Wikipedia article by its exact title. Use when the user wants to read about a Wikipedia article. Use the exact title from a search result; never invent a title.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Wikipedia article title to read."),
                    "language" to ToolProperty("string", "Wikipedia language code, such as en or bn."),
                    "max_chars" to ToolProperty("integer", "Maximum article extract length (100-1200 characters; default 1000)."),
                ),
                required = listOf("title"),
            ),
            parallelizable = true,
            execute = { args, _ ->
                ToolResults.fromJson(WikipediaToolExecutor.readArticle(ToolJson.actionArgs(args)))
            },
        ),
    )
}
