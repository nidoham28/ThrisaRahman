package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val PHONE_CONTROL_TOOL_NAME = "phone_control"

fun phoneControlToolSpec(): ToolSpec = toolSpec(
    name = PHONE_CONTROL_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Reads and controls the phone screen, lists or opens apps, captures screenshots, manages the phone alert, and posts notifications.",
        trigger = "The user asks to interact with the phone screen, inspect or capture it, list or open apps, ring the phone, or post a notification.",
        notFor = "Do not interact with private or sensitive content beyond the user's request. Do not submit a final destructive action without the user's authorization.",
        prerequisite = "Set `action` to the requested capability. Use a fresh screenshot before coordinate-based actions. Screen actions require Accessibility access; notifications require notification permission.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Phone capability to run.")
                putJsonArray("enum") {
                    add("read_screen")
                    add("tap")
                    add("long_press")
                    add("set_text")
                    add("scroll")
                    add("swipe")
                    add("back")
                    add("home")
                    add("recents")
                    add("notifications")
                    add("quick_settings")
                    add("list_apps")
                    add("open_app")
                    add("capture_screen")
                    add("phone_alert_control")
                    add("show_notification")
                    add("show_toast")
                }
            }
            putJsonObject("x") {
                put("type", "number")
                put("description", "Screen x coordinate for tap, long_press, or swipe start.")
            }
            putJsonObject("y") {
                put("type", "number")
                put("description", "Screen y coordinate for tap, long_press, or swipe start.")
            }
            putJsonObject("x2") {
                put("type", "number")
                put("description", "Screen x coordinate for swipe destination.")
            }
            putJsonObject("y2") {
                put("type", "number")
                put("description", "Screen y coordinate for swipe destination.")
            }
            putJsonObject("tap_count") {
                put("type", "integer")
                put("description", "Use 1 for a tap or 2 for a coordinate-based double tap; use 1 with a semantic target.")
                put("minimum", 1)
                put("maximum", 2)
                put("default", 1)
            }
            putJsonObject("target") {
                put("type", "string")
                put("description", "Visible accessibility label for a semantic tap, text field, or scroll container.")
            }
            putJsonObject("direction") {
                put("type", "string")
                put("description", "For scroll: up/down for the screen, or forward/backward for a target container.")
                putJsonArray("enum") {
                    add("up")
                    add("down")
                    add("forward")
                    add("backward")
                }
            }
            putJsonObject("text") {
                put("type", "string")
                put("description", "Text to enter into the focused or targeted field.")
            }
            putJsonObject("duration_ms") {
                put("type", "integer")
                put("description", "Swipe duration in milliseconds; defaults to 300.")
                put("minimum", 50)
                put("maximum", 5000)
                put("default", 300)
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Optional app name or package filter for list_apps.")
            }
            putJsonObject("include_system_apps") {
                put("type", "boolean")
                put("description", "Include system and non-launchable apps in list_apps.")
                put("default", false)
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "Maximum list_apps results, from 1 to 100; defaults to 50.")
                put("minimum", 1)
                put("maximum", 100)
                put("default", 50)
            }
            putJsonObject("app_name") {
                put("type", "string")
                put("description", "Display or common app name to open.")
                put("minLength", 1)
            }
            putJsonObject("package_name") {
                put("type", "string")
                put("description", "Exact Android package name to open.")
                put("minLength", 1)
            }
            putJsonObject("operation") {
                put("type", "string")
                put("description", "For phone_alert_control, start or stop the alert.")
                putJsonArray("enum") {
                    add("start")
                    add("stop")
                }
            }
            putJsonObject("sound") {
                put("type", "string")
                put("description", "Phone alert sound pattern.")
                putJsonArray("enum") {
                    add("beep")
                    add("ring")
                    add("urgent")
                }
                put("default", "beep")
            }
            putJsonObject("duration_seconds") {
                put("type", "integer")
                put("description", "Phone alert duration, from 5 to 60 seconds.")
                put("minimum", 5)
                put("maximum", 60)
                put("default", 30)
            }
            putJsonObject("title") {
                put("type", "string")
                put("description", "Notification heading; defaults to Naira.")
                put("default", "Naira")
            }
            putJsonObject("message") {
                put("type", "string")
                put("description", "Notification text, up to 700 characters.")
                put("maxLength", 700)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
