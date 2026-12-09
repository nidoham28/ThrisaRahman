package com.naira.assistant.core.tools.definition

import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Declaration for the standalone toast tool.
 *
 * A worker running while Naira is in the background has no visible chat, so the only way the
 * user learns the outcome is a toast or a notification posted by the app itself. Notifications
 * are a `phone_control` action.
 */

// ---------------------------------------------------------
// TOAST
// ---------------------------------------------------------

fun showToastTool() = toolSpec(
    name = "show_toast",
    description = universalToolDescription(
        purpose = "Shows one short message as an on-screen toast that disappears by itself.",
        trigger = "The user asks to be shown a short message on screen, or the assistant must report a quick result while a Naira screen is open.",
        notFor = "Do not use for a durable alert or for anything the user must act on; use `phone_control` with action `show_notification` when a notification must survive the app being hidden. Never use it to deliver the assistant's own chat reply.",
        prerequisite = "None. `message` should be at most about 120 characters; longer text is shortened for the screen.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("message") {
                put("type", "string")
                put("description", "The short text the user should see. Keep it under 120 characters.")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("message")) }
        put("additionalProperties", false)
    },
)
