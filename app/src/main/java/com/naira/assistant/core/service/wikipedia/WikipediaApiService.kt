package com.naira.assistant.core.service.wikipedia

import com.naira.assistant.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder

internal class WikipediaApiService(
    private val httpClient: HttpClient = sharedHttpClient,
) {
    suspend fun search(
        query: String,
        language: String,
        limit: Int,
    ): JsonObject {
        val body = request(
            language = language,
            parameters = mapOf(
                "action" to "query",
                "list" to "search",
                "srsearch" to query,
                "srnamespace" to "0",
                "srlimit" to limit.toString(),
                "srprop" to "snippet|wordcount|timestamp",
                "format" to "json",
                "formatversion" to "2",
            ),
        )
        return parseSearchResponse(body, query, language, limit)
    }

    suspend fun readArticle(
        title: String,
        language: String,
        maxCharacters: Int,
    ): JsonObject {
        val body = request(
            language = language,
            parameters = mapOf(
                "action" to "query",
                "prop" to "extracts|info",
                "titles" to title,
                "inprop" to "url",
                "explaintext" to "1",
                "exsectionformat" to "plain",
                "exchars" to maxCharacters.toString(),
                "format" to "json",
                "formatversion" to "2",
            ),
        )
        return parseArticleResponse(body, title, language, maxCharacters)
    }

    private suspend fun request(
        language: String,
        parameters: Map<String, String>,
    ): String {
        require(isValidLanguageCode(language)) {
            "The Wikipedia language must be a valid language code, such as en or bn."
        }
        val response = try {
            httpClient.get("https://$language.wikipedia.org/w/api.php") {
                parameters.forEach { (name, value) -> parameter(name, value) }
                header(HttpHeaders.Accept, "application/json")
                header(
                    HttpHeaders.UserAgent,
                    "NairaAssistant/${BuildConfig.VERSION_NAME} " +
                            "(https://github.com/nidoham28/ThrisaRahman)",
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            throw IllegalStateException(
                "Wikipedia request could not be completed. Check your connection and try again.",
                exception,
            )
        }

        if (response.status.value !in 200..299) {
            throw IllegalStateException(
                "Wikipedia request failed (HTTP ${response.status.value})."
            )
        }

        return try {
            response.bodyAsText()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            throw IllegalStateException("Wikipedia response could not be read.", exception)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val htmlTagRegex = Regex("<[^>]*>")
        private val whitespaceRegex = Regex("\\s+")

        private val sharedHttpClient = HttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 15_000
            }
        }

        internal fun parseSearchResponse(
            body: String,
            queryText: String,
            language: String,
            limit: Int,
        ): JsonObject {
            require(limit in 1..MAX_SEARCH_RESULTS)
            val root = parseRoot(body)
            root.apiError()?.let { throw IllegalStateException(it) }
            val query = root["query"] as? JsonObject
                ?: throw IllegalStateException("Wikipedia returned no search data.")
            val searchResults = query["search"] as? JsonArray
                ?: throw IllegalStateException("Wikipedia returned an invalid search result list.")
            val results = searchResults.mapNotNull { element ->
                val result = element as? JsonObject ?: return@mapNotNull null
                val title = result.string("title")?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                buildJsonObject {
                    put("title", title)
                    result["pageid"]?.let { put("page_id", it) }
                    put("snippet", cleanSnippet(result.string("snippet").orEmpty()))
                    result.int("wordcount")?.let { put("word_count", it) }
                    result.string("timestamp")?.let { put("last_updated", it) }
                    put("url", articleUrl(language, title))
                }
            }.take(limit)
            val totalHits = (query["searchinfo"] as? JsonObject)?.int("totalhits")
                ?: results.size

            return buildJsonObject {
                put("success", true)
                put("action", "search_wikipedia")
                put("query", queryText)
                put("language", language)
                put("total_hits", totalHits)
                put("count", results.size)
                put("results", buildJsonArray { results.forEach { add(it) } })
            }
        }

        internal fun parseArticleResponse(
            body: String,
            requestedTitle: String,
            language: String,
            maxCharacters: Int,
        ): JsonObject {
            require(isValidLanguageCode(language))
            val root = parseRoot(body)
            root.apiError()?.let { throw IllegalStateException(it) }
            val pages = (root["query"] as? JsonObject)?.get("pages") as? JsonArray
                ?: throw IllegalStateException("Wikipedia returned no article data.")
            val page = pages.firstOrNull() as? JsonObject
                ?: return articleNotFound(requestedTitle, language)
            if (page["missing"] != null || page.int("pageid") == null) {
                return articleNotFound(requestedTitle, language)
            }

            val title = page.string("title")?.takeIf(String::isNotBlank)
                ?: requestedTitle
            val extract = page.string("extract")
                ?: throw IllegalStateException("Wikipedia returned no readable article text.")
            val safeLength = maxCharacters.coerceIn(1, MAX_EXTRACT_CHARS)
            val content = extract.take(safeLength).let { bounded ->
                if (bounded.lastOrNull()?.isHighSurrogate() == true) bounded.dropLast(1) else bounded
            }
            val url = articleUrl(language, title)

            return buildJsonObject {
                put("success", true)
                put("action", "read_wikipedia_article")
                put("language", language)
                put("title", title)
                put("page_id", page["pageid"]!!)
                put("url", url)
                put("content", content)
                put("characters_returned", content.length)
                put("may_be_truncated", extract.length >= safeLength)
            }
        }

        private fun parseRoot(body: String): JsonObject {
            val root: JsonElement = try {
                json.parseToJsonElement(body)
            } catch (exception: SerializationException) {
                throw IllegalStateException("Wikipedia returned invalid JSON.", exception)
            }
            return root as? JsonObject
                ?: throw IllegalStateException("Wikipedia returned an invalid response.")
        }

        private fun JsonObject.apiError(): String? {
            val error = this["error"] as? JsonObject ?: return null
            val code = error.string("code")
            val info = error.string("info")?.take(240)
            return buildString {
                append("Wikipedia API request failed")
                code?.let { append(" (").append(it).append(")") }
                info?.takeIf(String::isNotBlank)?.let { append(": ").append(it) }
                append(".")
            }
        }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.int(key: String): Int? =
            (this[key] as? JsonPrimitive)?.intOrNull

        private fun cleanSnippet(snippet: String): String =
            whitespaceRegex.replace(
                htmlTagRegex.replace(snippet, " ")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replace("&#039;", "'")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&amp;", "&"),
                " ",
            ).trim().take(MAX_SNIPPET_CHARS)

        private fun articleUrl(language: String, title: String): String {
            require(isValidLanguageCode(language))
            val encodedTitle = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
                .replace("+", "%20")
            return "https://$language.wikipedia.org/wiki/$encodedTitle"
        }

        internal fun isValidLanguageCode(language: String): Boolean =
            languageCodeRegex.matches(language)

        private fun articleNotFound(title: String, language: String): JsonObject =
            buildJsonObject {
                put("success", false)
                put("action", "read_wikipedia_article")
                put("language", language)
                put("title", title)
                put("error", "No Wikipedia article was found for '$title'.")
            }

        private const val MAX_EXTRACT_CHARS = 1_200
        private const val MAX_SNIPPET_CHARS = 400
        private const val MAX_SEARCH_RESULTS = 10
        private val languageCodeRegex = Regex("[a-z]{2,3}(-[a-z0-9]{1,12})*")
    }
}
