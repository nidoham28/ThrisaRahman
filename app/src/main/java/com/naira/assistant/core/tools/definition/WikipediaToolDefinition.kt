package com.naira.assistant.core.tools.definition

import com.naira.assistant.core.tools.ToolDefinition
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val DEFAULT_SEARCH_LIMIT = 5
private const val MAX_SEARCH_LIMIT = 10
private const val DEFAULT_ARTICLE_CHARS = 1_000
private const val MAX_ARTICLE_CHARS = 1_200

fun searchWikipediaTool() = ToolDefinition(
    name = "search_wikipedia",
    description = universalToolDescription(
        purpose = "Searches Wikipedia and returns matching article titles, plain-text " +
                "snippets, page IDs, and source URLs.",
        trigger = "The user wants to find a Wikipedia article or discover Wikipedia sources " +
                "about a topic.",
        notFor = "Do not use to read an article (use `read_wikipedia_article`), to search " +
                "the general web, or to make changes to Wikipedia.",
        prerequisite = "A specific `query` is required. Search results are read-only and " +
                "must not be treated as verified beyond the returned Wikipedia source.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") {
                put("type", "string")
                put("description", "Topic or article terms to search for.")
                put("minLength", 1)
                put("maxLength", 200)
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "Maximum number of matching articles to return.")
                put("minimum", 1)
                put("maximum", MAX_SEARCH_LIMIT)
                put("default", DEFAULT_SEARCH_LIMIT)
            }
            putJsonObject("language") {
                put("type", "string")
                put("description", "Wikipedia language code, such as en or bn. Defaults to en.")
                put("pattern", "^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,12})*$")
                put("default", "en")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("query")) }
    },
)

fun readWikipediaArticleTool() = ToolDefinition(
    name = "read_wikipedia_article",
    description = universalToolDescription(
        purpose = "Reads a bounded plain-text extract from a Wikipedia article and returns " +
                "its actual title and source URL.",
        trigger = "The user asks to read or learn from a specific Wikipedia article, or " +
                "provides an article title after a Wikipedia search.",
        notFor = "Do not use to discover articles (use `search_wikipedia`), to read arbitrary " +
                "web pages, or to edit Wikipedia. This returns an extract, not a full article dump.",
        prerequisite = "A specific article `title` is required. English Wikipedia is used " +
                "unless a valid `language` code is supplied; report when no article is found.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("title") {
                put("type", "string")
                put("description", "Wikipedia article title to read.")
                put("minLength", 1)
                put("maxLength", 255)
            }
            putJsonObject("language") {
                put("type", "string")
                put("description", "Wikipedia language code, such as en or bn. Defaults to en.")
                put("pattern", "^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,12})*$")
                put("default", "en")
            }
            putJsonObject("max_chars") {
                put("type", "integer")
                put("description", "Maximum article extract length; MediaWiki permits up to 1,200.")
                put("minimum", 100)
                put("maximum", MAX_ARTICLE_CHARS)
                put("default", DEFAULT_ARTICLE_CHARS)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("title")) }
    },
)
