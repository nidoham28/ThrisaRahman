package com.naira.assistant.core.tools.definition

import com.naira.assistant.core.tools.ToolDefinition
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Function declarations for the two user-facing message tools.
 *
 * Both tools exist so the assistant can prove what it did: a worker running while Naira is
 * in the background has no visible chat, so the only way the user learns the outcome is a
 * toast or a notification posted by the app itself.
 */

// ---------------------------------------------------------
// TOAST
// ---------------------------------------------------------

fun showToastTool() = ToolDefinition(
    name = "show_toast",
    description = universalToolDescription(
        purpose = "Shows one short message as an on-screen toast that disappears by itself.",
        trigger = "The user asks to be shown a short message on screen, or the assistant must report a quick result while a Naira screen is open.",
        notFor = "Do not use for a durable alert or for anything the user must act on; `show_notification` is the channel that survives the app being hidden. Never use it to deliver the assistant's own chat reply.",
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

// ---------------------------------------------------------
// NOTIFICATION
// ---------------------------------------------------------

fun showNotificationTool() = ToolDefinition(
    name = "show_notification",
    description = universalToolDescription(
        purpose = "Posts one message to the Android notification tray, where it stays until the user dismisses it or opens Naira.",
        trigger = "A result must reach the user while Naira is in the background, or the user asks for a notification.",
        notFor = "Do not use for a short message while a Naira screen is clearly visible; `show_toast` is the lighter channel. Never post unrelated, repeated, or advertising notifications.",
        prerequisite = "Post notifications permission must be granted in Settings → Permissions; otherwise the tool reports that it could not post.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("title") {
                put("type", "string")
                put("description", "Short bold heading, about 60 characters. Default: Naira.")
                put("default", "Naira")
            }
            putJsonObject("message") {
                put("type", "string")
                put("description", "The result text the user should read. Keep it under 700 characters.")
            }
        }
        putJsonArray("required") { add(JsonPrimitive("message")) }
        put("additionalProperties", false)
    },
)
