package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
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

fun wikipediaManagementToolBlueprint(): ToolBlueprint = toolBlueprint<WikipediaManagementArgs>(
    name = WIKIPEDIA_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Searches Wikipedia and reads bounded plain-text article extracts.",
        trigger = "The user wants to find or read a Wikipedia article.",
        notFor = "Do not use to search the general web, read arbitrary web pages, edit Wikipedia, or make changes.",
        prerequisite = "Set `action` to `search_wikipedia` or `read_wikipedia_article`. Search requires `query`; article reading requires `title`.",
    ),
)
