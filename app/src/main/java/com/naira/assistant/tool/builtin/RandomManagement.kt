package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.definition.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val RANDOM_MANAGEMENT_TOOL_NAME = "random_management"

fun randomManagementToolSpec(): ToolSpec = toolSpec(
    name = RANDOM_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Generates a device-side random number or boolean, or selects a random photo from the device.",
        trigger = "The user requests a random number, coin flip or yes/no outcome, or a random photo from their library.",
        notFor = "Never invent a random outcome or describe a photo before the tool returns it. This does not generate or edit images.",
        prerequisite = "Set `action` to `random_number`, `random_boolean`, or `random_picture`. Photo/media permission is required only for `random_picture`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Random capability to run.")
                putJsonArray("enum") {
                    add("random_number")
                    add("random_boolean")
                    add("random_picture")
                }
            }
            putJsonObject("min") {
                put("type", "integer")
                put("description", "Inclusive random-number lower bound; defaults to 1.")
                put("default", 1)
            }
            putJsonObject("max") {
                put("type", "integer")
                put("description", "Inclusive random-number upper bound; defaults to 100.")
                put("default", 100)
            }
            putJsonObject("guess") {
                put("type", "boolean")
                put("description", "The user's explicit true/false guess, if one was made.")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
