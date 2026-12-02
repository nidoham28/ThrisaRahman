package com.naira.assistant.core.tools.executor

import com.naira.assistant.core.service.wikipedia.WikipediaApiService
import com.naira.assistant.domain.FunctionCall
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

internal object WikipediaToolExecutor {
    private val service = WikipediaApiService()

    suspend fun search(call: FunctionCall): JsonObject {
        val query = call.stringArgument("query")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return errorResult("A non-empty Wikipedia search query is required.")
        if (query.length > MAX_QUERY_LENGTH) {
            return errorResult("The Wikipedia search query must be $MAX_QUERY_LENGTH characters or fewer.")
        }

        val limit = call.intArgument("limit") ?: DEFAULT_SEARCH_LIMIT
        if (limit !in 1..MAX_SEARCH_LIMIT) {
            return errorResult("The Wikipedia result limit must be between 1 and $MAX_SEARCH_LIMIT.")
        }

        val language = call.languageArgument() ?: return errorResult(
            "The Wikipedia language must be a valid language code, such as en or bn."
        )

        return service.search(query, language, limit)
    }

    suspend fun readArticle(call: FunctionCall): JsonObject {
        val title = call.stringArgument("title")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return errorResult("A non-empty Wikipedia article title is required.")
        if (title.length > MAX_TITLE_LENGTH) {
            return errorResult("The Wikipedia article title must be $MAX_TITLE_LENGTH characters or fewer.")
        }

        val maxCharacters = call.intArgument("max_chars") ?: DEFAULT_ARTICLE_CHARS
        if (maxCharacters !in MIN_ARTICLE_CHARS..MAX_ARTICLE_CHARS) {
            return errorResult(
                "The Wikipedia extract length must be between $MIN_ARTICLE_CHARS and $MAX_ARTICLE_CHARS characters."
            )
        }

        val language = call.languageArgument() ?: return errorResult(
            "The Wikipedia language must be a valid language code, such as en or bn."
        )

        return service.readArticle(title, language, maxCharacters)
    }

    private fun FunctionCall.stringArgument(name: String): String? {
        val value = args[name] as? JsonPrimitive ?: return null
        return value.contentOrNull.takeIf { value.isString }
    }

    private fun FunctionCall.intArgument(name: String): Int? {
        val value = args[name] as? JsonPrimitive ?: return null
        if (value.isString) return null
        return value.intOrNull
    }

    private fun FunctionCall.languageArgument(): String? {
        val value = args["language"] ?: return DEFAULT_LANGUAGE
        val primitive = value as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        val language = primitive.content.trim().lowercase()
        return language.takeIf { WikipediaApiService.isValidLanguageCode(it) }
    }

    private fun errorResult(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }

    private const val DEFAULT_LANGUAGE = "en"
    private const val DEFAULT_SEARCH_LIMIT = 5
    private const val MAX_SEARCH_LIMIT = 10
    private const val MAX_QUERY_LENGTH = 200
    private const val MAX_TITLE_LENGTH = 255
    private const val DEFAULT_ARTICLE_CHARS = 1_000
    private const val MIN_ARTICLE_CHARS = 100
    private const val MAX_ARTICLE_CHARS = 1_200
}
