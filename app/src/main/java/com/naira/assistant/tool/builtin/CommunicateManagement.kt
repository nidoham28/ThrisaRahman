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

const val COMMUNICATE_MANAGEMENT_TOOL_NAME = "communicate_management"

fun communicateManagementToolSpec(): ToolSpec = toolSpec(
    name = COMMUNICATE_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Finds saved email contacts, prepares email or text-message drafts, and opens Android's text share sheet.",
        trigger = "The user asks to look up an email contact, draft an email or text message, or share specific text.",
        notFor = "These actions do not send messages automatically. Never invent an email address or phone number; use `phone_control` to interact with a messaging app.",
        prerequisite = "Set `action` to `find_email_contact`, `compose_email`, `compose_message`, or `share_text`. Contact lookup requires `query`; drafts require `body`; sharing requires `text`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Communication capability to run.")
                putJsonArray("enum") {
                    add("compose_email")
                    add("compose_message")
                    add("share_text")
                    add("find_email_contact")
                }
            }
            putJsonObject("to") {
                put("type", "string")
                put("description", "Optional comma-separated contact names or email addresses for compose_email. Omit for manual recipient selection.")
            }
            putJsonObject("subject") {
                put("type", "string")
                put("description", "Optional email subject.")
            }
            putJsonObject("body") {
                put("type", "string")
                put("description", "Required message body for compose_email or compose_message.")
            }
            putJsonObject("phone_number") {
                put("type", "string")
                put("description", "Optional recipient number for compose_message. Omit when unknown so the user can choose.")
            }
            putJsonObject("title") {
                put("type", "string")
                put("description", "Optional Android Sharesheet title for share_text.")
            }
            putJsonObject("text") {
                put("type", "string")
                put("description", "Text to pass to Android's Sharesheet for share_text.")
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Contact name or email address to search for with find_email_contact.")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
