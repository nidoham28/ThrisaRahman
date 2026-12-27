package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val PHONE_CONTROL_TOOL_NAME = "phone_control"

@Suppress("EnumEntryName")
@Serializable
enum class PhoneControlAction {
    @SerialName("read_screen") read_screen,
    @SerialName("tap") tap,
    @SerialName("long_press") long_press,
    @SerialName("set_text") set_text,
    @SerialName("scroll") scroll,
    @SerialName("swipe") swipe,
    @SerialName("back") back,
    @SerialName("home") home,
    @SerialName("recents") recents,
    @SerialName("notifications") notifications,
    @SerialName("quick_settings") quick_settings,
    @SerialName("list_apps") list_apps,
    @SerialName("open_app") open_app,
    @SerialName("capture_screen") capture_screen,
    @SerialName("phone_alert_control") phone_alert_control,
    @SerialName("show_notification") show_notification,
    @SerialName("show_toast") show_toast,
}

@Suppress("EnumEntryName")
@Serializable
enum class ScrollDirection {
    @SerialName("up") up,
    @SerialName("down") down,
    @SerialName("forward") forward,
    @SerialName("backward") backward,
}

@Suppress("EnumEntryName")
@Serializable
enum class PhoneAlertOperation {
    @SerialName("start") start,
    @SerialName("stop") stop,
}

@Suppress("EnumEntryName")
@Serializable
enum class PhoneAlertSound {
    @SerialName("beep") beep,
    @SerialName("ring") ring,
    @SerialName("urgent") urgent,
}

@Serializable
data class PhoneControlArgs(
    @property:LLMDescription("Phone capability to run.")
    val action: PhoneControlAction,
    @property:LLMDescription("Screen x coordinate for tap, long_press, or swipe start.")
    val x: Double? = null,
    @property:LLMDescription("Screen y coordinate for tap, long_press, or swipe start.")
    val y: Double? = null,
    @property:LLMDescription("Screen x coordinate for swipe destination.")
    val x2: Double? = null,
    @property:LLMDescription("Screen y coordinate for swipe destination.")
    val y2: Double? = null,
    @property:LLMDescription("Use 1 for a tap or 2 for a coordinate-based double tap; use 1 with a semantic target.")
    val tap_count: Int? = null,
    @property:LLMDescription("Visible accessibility label for a semantic tap, text field, or scroll container.")
    val target: String? = null,
    @property:LLMDescription("For scroll: up/down for the screen, or forward/backward for a target container.")
    val direction: ScrollDirection? = null,
    @property:LLMDescription("Text to enter into the focused or targeted field.")
    val text: String? = null,
    @property:LLMDescription("Swipe duration in milliseconds; defaults to 300.")
    val duration_ms: Int? = null,
    @property:LLMDescription("Optional app name or package filter for list_apps.")
    val query: String? = null,
    @property:LLMDescription("Include system and non-launchable apps in list_apps.")
    val include_system_apps: Boolean? = null,
    @property:LLMDescription("Maximum list_apps results, from 1 to 100; defaults to 50.")
    val limit: Int? = null,
    @property:LLMDescription("Display or common app name to open.")
    val app_name: String? = null,
    @property:LLMDescription("Exact Android package name to open.")
    val package_name: String? = null,
    @property:LLMDescription("For phone_alert_control, start or stop the alert.")
    val operation: PhoneAlertOperation? = null,
    @property:LLMDescription("Phone alert sound pattern.")
    val sound: PhoneAlertSound? = null,
    @property:LLMDescription("Phone alert duration, from 5 to 60 seconds.")
    val duration_seconds: Int? = null,
    @property:LLMDescription("Notification heading; defaults to Naira.")
    val title: String? = null,
    @property:LLMDescription("Notification text, up to 700 characters.")
    val message: String? = null,
)

fun phoneControlToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = PHONE_CONTROL_TOOL_NAME,
        description = """
            - **Purpose:** Reads and controls the phone screen, lists or opens apps, captures screenshots, manages the phone alert, and posts notifications.
            - **Mandatory trigger:** The user asks to interact with the phone screen, inspect or capture it, list or open apps, ring the phone, or post a notification.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Do not interact with private or sensitive content beyond the user's request. Do not submit a final destructive action without the user's authorization.
            - **Prerequisites:** Set `action` to the requested capability. Use a fresh screenshot before coordinate-based actions. Screen actions require Accessibility access; notifications require notification permission.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Phone capability to run. One of: read_screen, tap, long_press, set_text, scroll, swipe, back, home, recents, notifications, quick_settings, list_apps, open_app, capture_screen, phone_alert_control, show_notification, show_toast."),
                "x" to ToolProperty("number", "Screen x coordinate for tap, long_press, or swipe start."),
                "y" to ToolProperty("number", "Screen y coordinate for tap, long_press, or swipe start."),
                "x2" to ToolProperty("number", "Screen x coordinate for swipe destination."),
                "y2" to ToolProperty("number", "Screen y coordinate for swipe destination."),
                "tap_count" to ToolProperty("integer", "Use 1 for a tap or 2 for a coordinate-based double tap; use 1 with a semantic target."),
                "target" to ToolProperty("string", "Visible accessibility label for a semantic tap, text field, or scroll container."),
                "direction" to ToolProperty("string", "For scroll: up/down for the screen, or forward/backward for a target container. One of: up, down, forward, backward."),
                "text" to ToolProperty("string", "Text to enter into the focused or targeted field."),
                "duration_ms" to ToolProperty("integer", "Swipe duration in milliseconds; defaults to 300."),
                "query" to ToolProperty("string", "Optional app name or package filter for list_apps."),
                "include_system_apps" to ToolProperty("boolean", "Include system and non-launchable apps in list_apps."),
                "limit" to ToolProperty("integer", "Maximum list_apps results, from 1 to 100; defaults to 50."),
                "app_name" to ToolProperty("string", "Display or common app name to open."),
                "package_name" to ToolProperty("string", "Exact Android package name to open."),
                "operation" to ToolProperty("string", "For phone_alert_control, start or stop the alert. One of: start, stop."),
                "sound" to ToolProperty("string", "Phone alert sound pattern. One of: beep, ring, urgent."),
                "duration_seconds" to ToolProperty("integer", "Phone alert duration, from 5 to 60 seconds."),
                "title" to ToolProperty("string", "Notification heading; defaults to Naira."),
                "message" to ToolProperty("string", "Notification text, up to 700 characters."),
            ),
            required = listOf("action"),
        ),
    ),
)
