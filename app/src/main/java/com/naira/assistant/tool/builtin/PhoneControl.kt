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
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Screen, app, alert, notification and toast tools, each as an independent tool. */
object PhoneControl : ToolManagement() {

    private val scrollDirection = ToolProperty(
        type = "string",
        description = "Scroll direction: up/down for the screen, or forward/backward for a target container.",
        enum = listOf("up", "down", "forward", "backward"),
    )

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "read_screen",
            description = "Reads the current phone screen's accessibility text and controls. Use when the user asks what is on screen or before interacting with a specific field or control on the screen.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(
                    executeReadScreenText(ToolJson.actionArgs(args), environment.appContext),
                )
            },
        ),
        managedTool(
            name = "capture_screen",
            description = "Captures the phone screen as a screenshot with a text summary. Use when the user asks for a screenshot or when visual inspection is needed. Call this before coordinate-based screen actions.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("capture_screen", environment) { context ->
                    executeCaptureScreen(ToolJson.phoneActionArgs(args), context)
                }
            },
        ),
        managedTool(
            name = "tap_screen",
            description = "Taps the phone screen. Use screen coordinates from the latest screenshot, or provide a visible accessibility target label for a semantic tap. Use tap_count=2 only with coordinates for a double tap.",
            parameters = ToolParameters(
                properties = mapOf(
                    "x" to ToolProperty("number", "Screen x coordinate from the latest screenshot."),
                    "y" to ToolProperty("number", "Screen y coordinate from the latest screenshot."),
                    "target" to ToolProperty("string", "Visible accessibility label of the control to tap."),
                    "tap_count" to ToolProperty("integer", "Use 1 for a tap or 2 for a coordinate-based double tap."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("tap_screen", environment) { context ->
                    val tapCount = ToolJson.intValue(args, "tap_count") ?: 1
                    val target = ToolJson.jsonStringArg(args, "target")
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
            },
        ),
        managedTool(
            name = "long_press_screen",
            description = "Long-presses the phone screen at coordinates from the latest screenshot. Use when the user asks to long-press a control or item.",
            parameters = ToolParameters(
                properties = mapOf(
                    "x" to ToolProperty("number", "Screen x coordinate from the latest screenshot."),
                    "y" to ToolProperty("number", "Screen y coordinate from the latest screenshot."),
                ),
                required = listOf("x", "y"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("long_press_screen", environment) { context ->
                    executePerformScreenAction(
                        ToolJson.phoneActionArgs(args, "long_press"),
                        context,
                    )
                }
            },
        ),
        managedTool(
            name = "set_text",
            description = "Enters text into a focused or targeted editable field on the phone screen. Use when the user asks to type or fill in text. This enters the text but does not submit it.",
            parameters = ToolParameters(
                properties = mapOf(
                    "text" to ToolProperty("string", "Text to enter into the field."),
                    "target" to ToolProperty("string", "Optional visible accessibility label of the text field."),
                ),
                required = listOf("text"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("set_text", environment) { context ->
                    executePerformScreenAction(
                        ToolJson.phoneActionArgs(args, "type_text"),
                        context,
                    )
                }
            },
        ),
        managedTool(
            name = "scroll_screen",
            description = "Scrolls the phone screen up or down, or scrolls a visible target container forward or backward. Use when the user asks to scroll the screen or a list.",
            parameters = ToolParameters(
                properties = mapOf(
                    "direction" to scrollDirection,
                    "target" to ToolProperty("string", "Optional visible accessibility label of the scroll container."),
                ),
                required = listOf("direction"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("scroll_screen", environment) { context ->
                    val direction = ToolJson.stringValue(args, "direction")?.trim()?.lowercase()
                    val screenAction = when (direction) {
                        "up" -> "scroll_up"
                        "down" -> "scroll_down"
                        else -> "scroll_element"
                    }
                    executePerformScreenAction(
                        ToolJson.phoneActionArgs(args, screenAction),
                        context,
                    )
                }
            },
        ),
        managedTool(
            name = "swipe_screen",
            description = "Swipes across the phone screen from one coordinate to another. Use coordinates from the latest screenshot and an optional duration in milliseconds.",
            parameters = ToolParameters(
                properties = mapOf(
                    "x" to ToolProperty("number", "Start x coordinate."),
                    "y" to ToolProperty("number", "Start y coordinate."),
                    "x2" to ToolProperty("number", "Destination x coordinate."),
                    "y2" to ToolProperty("number", "Destination y coordinate."),
                    "duration_ms" to ToolProperty("integer", "Swipe duration in milliseconds; defaults to 300."),
                ),
                required = listOf("x", "y", "x2", "y2"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("swipe_screen", environment) { context ->
                    executePerformScreenAction(
                        ToolJson.phoneActionArgs(args, "swipe"),
                        context,
                    )
                }
            },
        ),
        managedTool(
            name = "navigate_back",
            description = "Presses Android's Back button on the phone screen. Use when the user asks to go back.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("navigate_back", environment) { context ->
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, "back"), context)
                }
            },
        ),
        managedTool(
            name = "navigate_home",
            description = "Navigates to the Android Home screen. Use when the user asks to go home or return to the home screen.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("navigate_home", environment) { context ->
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, "home"), context)
                }
            },
        ),
        managedTool(
            name = "open_recents",
            description = "Opens Android's recent apps overview. Use when the user asks to see recent apps.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("open_recents", environment) { context ->
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, "recents"), context)
                }
            },
        ),
        managedTool(
            name = "open_notifications",
            description = "Opens Android's notification shade. Use when the user asks to see notifications.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("open_notifications", environment) { context ->
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, "notifications"), context)
                }
            },
        ),
        managedTool(
            name = "open_quick_settings",
            description = "Opens Android's Quick Settings panel. Use when the user asks to open quick settings.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                executeScreenTool("open_quick_settings", environment) { context ->
                    executePerformScreenAction(ToolJson.phoneActionArgs(args, "quick_settings"), context)
                }
            },
        ),
        managedTool(
            name = "list_installed_apps",
            description = "Lists installed apps on the device with optional name or package filter. Use when the user asks which apps are installed or wants to find an app's package name.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Optional app name or package filter."),
                    "include_system_apps" to ToolProperty("boolean", "Include system and non-launchable apps."),
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 50)."),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                val response = withContext(Dispatchers.IO) {
                    executeListInstalledApps(ToolJson.actionArgs(args), environment.appContext)
                }
                ToolResults.fromJson(response)
            },
        ),
        managedTool(
            name = "open_app",
            description = "Opens an installed Android app by display name or exact package name. Use when the user asks to open or launch an app.",
            parameters = ToolParameters(
                properties = mapOf(
                    "app_name" to ToolProperty("string", "Display or common app name to open."),
                    "package_name" to ToolProperty("string", "Exact Android package name to open."),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                val response = withContext(Dispatchers.IO) {
                    executeOpenApp(ToolJson.actionArgs(args), environment.appContext)
                }
                ToolResults.fromJson(response)
            },
        ),
        managedTool(
            name = "control_phone_alert",
            description = "Starts or stops the phone alert ringtone used to find the phone. Use when the user asks to ring their phone or stop the ringing.",
            parameters = ToolParameters(
                properties = mapOf(
                    "operation" to ToolProperty(
                        type = "string",
                        description = "Whether to start or stop the phone alert.",
                        enum = listOf("start", "stop"),
                    ),
                    "sound" to ToolProperty(
                        type = "string",
                        description = "Phone alert sound pattern.",
                        enum = listOf("beep", "ring", "urgent"),
                    ),
                    "duration_seconds" to ToolProperty("integer", "Phone alert duration, from 5 to 60 seconds."),
                ),
                required = listOf("operation"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val operation = ToolJson.stringValue(args, "operation")?.trim()?.lowercase()
                    ?: return@managedTool ToolResults.fromJson(error("'operation' must be start or stop."))
                ToolResults.fromJson(
                    executePhoneAlertControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), operation),
                        environment.appContext,
                    ),
                )
            },
        ),
        managedTool(
            name = "show_notification",
            description = "Posts a notification to the system tray that stays until dismissed. Use when the user asks for a notification or to report a completed task while no Naira screen is visible.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Notification heading; defaults to Naira."),
                    "message" to ToolProperty("string", "Notification text, up to 700 characters."),
                ),
                required = listOf("message"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(executeShowNotification(ToolJson.actionArgs(args), environment.appContext))
            },
        ),
        managedTool(
            name = "show_toast",
            description = "Shows a short on-screen toast message. Use only for a brief confirmation while a Naira screen is visible; use show_notification for longer text or when no Naira screen is visible.",
            parameters = ToolParameters(
                properties = mapOf(
                    "message" to ToolProperty("string", "Toast text, up to 120 characters."),
                ),
                required = listOf("message"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(executeShowToast(ToolJson.actionArgs(args), environment.appContext))
            },
        ),
    )

    /**
     * Runs a screen tool inside the common failure contract: an executor exception becomes a
     * structured error JSON, and the last capture is still released to the caller.
     */
    private suspend fun executeScreenTool(
        toolName: String,
        environment: ToolEnvironment,
        block: suspend (android.content.Context) -> JsonObject,
    ): ToolExecutionResult {
        val response = try {
            block(environment.appContext)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            ToolResults.failureJson(toolName, exception)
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
