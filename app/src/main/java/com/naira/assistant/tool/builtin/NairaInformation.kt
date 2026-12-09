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

const val NAIRA_INFORMATION_TOOL_NAME = "naira_information"

fun nairaInformationToolSpec(): ToolSpec = toolSpec(
    name = NAIRA_INFORMATION_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Returns public information about Naira Assistant's identity, purpose, capabilities, or developer.",
        trigger = "The user asks who Naira is, what it is for or can do, or who developed it.",
        notFor = "Do not use for general technical support or disclose private/internal details, source code, credentials, or secrets.",
        prerequisite = "Set `action` to `get_naira_info` and select the matching `topic`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Naira information capability to run.")
                putJsonArray("enum") { add("get_naira_info") }
            }
            putJsonObject("topic") {
                put("type", "string")
                put("description", "Public information topic.")
                putJsonArray("enum") {
                    add(JsonPrimitive("about_naira"))
                    add(JsonPrimitive("developer"))
                    add(JsonPrimitive("purpose"))
                    add(JsonPrimitive("capabilities"))
                    add(JsonPrimitive("identity"))
                }
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
