package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val WIKIPEDIA_MANAGEMENT_TOOL_NAME = "wikipedia_management"

@Suppress("EnumEntryName")
@Serializable
enum class WikipediaAction {
    @SerialName("search_wikipedia") search_wikipedia,
    @SerialName("read_wikipedia_article") read_wikipedia_article,
}

@Serializable
data class WikipediaManagementArgs(
    @property:LLMDescription("Wikipedia capability to run.")
    val action: WikipediaAction,
    @property:LLMDescription("Topic or article terms to search for.")
    val query: String? = null,
    @property:LLMDescription("Wikipedia article title to read.")
    val title: String? = null,
    @property:LLMDescription("Wikipedia language code, such as en or bn.")
    val language: String? = null,
    @property:LLMDescription("Maximum number of matching articles.")
    val limit: Int? = null,
    @property:LLMDescription("Maximum article extract length.")
    val max_chars: Int? = null,
)

fun wikipediaManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = WIKIPEDIA_MANAGEMENT_TOOL_NAME,
        description = "Searches Wikipedia and reads bounded plain-text article extracts. Use when the user wants to find or read a Wikipedia article. Set action to search_wikipedia or read_wikipedia_article; search requires query and article reading requires title. Do not use to search the general web, read arbitrary web pages, edit Wikipedia, or make changes.",
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Wikipedia capability to run. One of: search_wikipedia, read_wikipedia_article."),
                "query" to ToolProperty("string", "Topic or article terms to search for."),
                "title" to ToolProperty("string", "Wikipedia article title to read."),
                "language" to ToolProperty("string", "Wikipedia language code, such as en or bn."),
                "limit" to ToolProperty("integer", "Maximum number of matching articles."),
                "max_chars" to ToolProperty("integer", "Maximum article extract length."),
            ),
            required = listOf("action"),
        ),
    ),
)
