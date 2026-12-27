package com.naira.assistant.tool.installed

import com.naira.assistant.core.tools.executor.WikipediaToolExecutor
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

const val WIKIPEDIA_MANAGEMENT_TOOL_NAME = "wikipedia_management"

@Suppress("EnumEntryName")
@Serializable
enum class WikipediaAction {
    @SerialName("search_wikipedia") search_wikipedia,
    @SerialName("read_wikipedia_article") read_wikipedia_article,
}

@Serializable
data class WikipediaManagementArgs(
    val action: WikipediaAction,
    val query: String? = null,
    val title: String? = null,
    val language: String? = null,
    val limit: Int? = null,
    val max_chars: Int? = null,
)

/** Wikipedia search and bounded article extract reading. */
object WikipediaManagement : ToolManagement() {

    override val name: String = WIKIPEDIA_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Searches Wikipedia and reads bounded plain-text article extracts. Use when the user wants to find or read a Wikipedia article. Set action to search_wikipedia or read_wikipedia_article; search requires query and article reading requires title. Do not use to search the general web, read arbitrary web pages, edit Wikipedia, or make changes."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Wikipedia capability to run. One of: search_wikipedia, read_wikipedia_article."),
            "query" to ToolProperty("string", "Topic or article terms to search for."),
            "title" to ToolProperty("string", "Wikipedia article title to read."),
            "language" to ToolProperty("string", "Wikipedia language code, such as en or bn."),
            "limit" to ToolProperty("integer", "Maximum number of matching articles."),
            "max_chars" to ToolProperty("integer", "Maximum article extract length."),
        ),
        required = listOf("action"),
    )

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid Wikipedia management action is required.")
                },
            )
        val actionArgs = ToolJson.actionArgs(args)
        val response = when (action) {
            "search_wikipedia" -> WikipediaToolExecutor.search(actionArgs)
            "read_wikipedia_article" -> WikipediaToolExecutor.readArticle(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown Wikipedia management action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }
}
