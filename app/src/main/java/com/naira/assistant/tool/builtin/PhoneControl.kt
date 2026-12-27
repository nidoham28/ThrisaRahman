package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.AppToolExecutor.executeListInstalledApps
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeOpenApp
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executePhoneAlertControl
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowNotification
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowToast
import com.naira.assistant.core.tools.executor.ScreenToolExecutor
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeCaptureScreen
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executePerformScreenAction
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeReadScreenText
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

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
    val action: PhoneControlAction,
    val x: Double? = null,
    val y: Double? = null,
    val x2: Double? = null,
    val y2: Double? = null,
    val tap_count: Int? = null,
    val target: String? = null,
    val direction: ScrollDirection? = null,
    val text: String? = null,
    val duration_ms: Int? = null,
    val query: String? = null,
    val include_system_apps: Boolean? = null,
    val limit: Int? = null,
    val app_name: String? = null,
    val package_name: String? = null,
    val operation: PhoneAlertOperation? = null,
    val sound: PhoneAlertSound? = null,
    val duration_seconds: Int? = null,
    val title: String? = null,
    val message: String? = null,
)

/** Screen, app, alert, toast and notification control. */
object PhoneControl : ToolManagement() {

    override val name: String = PHONE_CONTROL_TOOL_NAME

    override val description: String =
        "Reads and controls the phone screen, lists or opens apps, captures screenshots, manages the phone alert, and posts notifications. Use when the user asks to interact with the phone screen, inspect or capture it, list or open apps, ring the phone, or post a notification. Set action to the requested capability; use a fresh screenshot before coordinate-based actions. Screen actions require Accessibility access and notifications require notification permission. Do not interact with private or sensitive content beyond the user's request, and do not submit a final destructive action without the user's authorization."

    override val parameters: ToolParameters = ToolParameters(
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
    )

    override val settingsPermissionRequired: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val context = environment.appContext
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(error("A valid phone control action is required."))

        val isScreenAction = action in setOf(
            "tap", "long_press", "set_text", "scroll", "swipe", "back", "home", "recents",
            "notifications", "quick_settings", "capture_screen",
        )
        if (isScreenAction) {
            return executeScreenTool(environment, action, args)
        }

        val response = when (action) {
            "read_screen" -> executeReadScreenText(ToolJson.phoneActionArgs(args), context)
            "list_apps" -> withContext(Dispatchers.IO) {
                executeListInstalledApps(ToolJson.actionArgs(args), context)
            }
            "open_app" -> withContext(Dispatchers.IO) {
                executeOpenApp(ToolJson.actionArgs(args), context)
            }
            "phone_alert_control" -> executePhoneAlertControl(
                ToolJson.phoneActionArgs(args, operationAsAction = true),
                context,
            )
            "show_notification" -> executeShowNotification(ToolJson.actionArgs(args), context)
            "show_toast" -> executeShowToast(ToolJson.actionArgs(args), context)
            else -> error("Unknown phone control action '$action'.")
        }
        return ToolResults.fromJson(response)
    }

    /**
     * Runs a screen action inside the same failure contract as other tools: an executor
     * exception becomes a structured error JSON instead of escaping [execute], and the last
     * capture is still released to the caller.
     */
    private suspend fun executeScreenTool(
        environment: ToolEnvironment,
        action: String,
        args: JsonObject,
    ): ToolExecutionResult {
        val context = environment.appContext
        val response = try {
            when (action) {
                "capture_screen" -> executeCaptureScreen(ToolJson.phoneActionArgs(args), context)
                "tap" -> {
                    val tapCount = (args["tap_count"] as? JsonPrimitive)?.intOrNull ?: 1
                    val target = (args["target"] as? JsonPrimitive)?.contentOrNull
                    if (!target.isNullOrBlank() && tapCount == 2) {
                        error("A double tap needs coordinates from a fresh screenshot; semantic targets support one tap.")
                    } else {
                        val screenAction = when {
                            !target.isNullOrBlank() -> "click_element"
                            tapCount == 2 -> "double_tap"
                            else -> "tap"
                        }
                        executePerformScreenAction(
                            ToolJson.phoneActionArgs(args, screenAction, removeTapCount = true),
                            context,
                        )
                    }
                }
                "long_press", "set_text", "swipe", "back", "home", "recents",
                "notifications", "quick_settings" -> {
                    val screenAction = if (action == "set_text") "type_text" else action
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, screenAction), context)
                }
                "scroll" -> {
                    val direction = (args["direction"] as? JsonPrimitive)?.contentOrNull
                    val screenAction = when (direction) {
                        "up" -> "scroll_up"
                        "down" -> "scroll_down"
                        else -> "scroll_element"
                    }
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, screenAction), context)
                }
                else -> error("Unknown phone control action '$action'.")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            ToolResults.failureJson(name, exception)
        }
        return ToolExecutionResult(
            text = response.toString(),
            response = response,
            image = ScreenToolExecutor.consumeLastCapture(),
        )
    }

    private fun error(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }
}
