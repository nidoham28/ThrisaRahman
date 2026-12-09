package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val WIKIPEDIA_MANAGEMENT_TOOL_NAME = "wikipedia_management"

fun wikipediaManagementToolSpec(): ToolSpec = toolSpec(
    name = WIKIPEDIA_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Searches Wikipedia and reads bounded plain-text article extracts.",
        trigger = "The user wants to find or read a Wikipedia article.",
        notFor = "Do not use to search the general web, read arbitrary web pages, edit Wikipedia, or make changes.",
        prerequisite = "Set `action` to `search_wikipedia` or `read_wikipedia_article`. Search requires `query`; article reading requires `title`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Wikipedia capability to run.")
                putJsonArray("enum") {
                    add("search_wikipedia")
                    add("read_wikipedia_article")
                }
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Topic or article terms to search for.")
                put("minLength", 1)
                put("maxLength", 200)
            }
            putJsonObject("title") {
                put("type", "string")
                put("description", "Wikipedia article title to read.")
                put("minLength", 1)
                put("maxLength", 255)
            }
            putJsonObject("language") {
                put("type", "string")
                put("description", "Wikipedia language code, such as en or bn.")
                put("pattern", "^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,12})*$")
                put("default", "en")
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "Maximum number of matching articles.")
                put("minimum", 1)
                put("maximum", 10)
                put("default", 5)
            }
            putJsonObject("max_chars") {
                put("type", "integer")
                put("description", "Maximum article extract length.")
                put("minimum", 100)
                put("maximum", 1200)
                put("default", 1000)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
