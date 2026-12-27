package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.AppToolExecutor
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeBluetoothControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeFlashlightControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeWifiControl
import com.naira.assistant.core.tools.executor.DeviceToolExecutor.executeGetDeviceInfo
import com.naira.assistant.core.tools.executor.TimeToolExecutor.executeGetCurrentTime
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Time, device info, hardware switches and app-install checks as independent tools. */
object DeviceManagement : ToolManagement() {

    private val switchOperation = ToolProperty(
        type = "string",
        description = "Switch operation to perform.",
        enum = listOf("turn_on", "turn_off", "check_status"),
    )

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "get_current_time",
            description = "Returns the current date, time, weekday, timezone, and Unix timestamps for a timezone. Use when the user asks for the current time or date, or when another tool needs a reliable timestamp.",
            parameters = ToolParameters(
                properties = mapOf(
                    "timezone" to ToolProperty("string", "Optional IANA timezone such as Asia/Dhaka; defaults to Asia/Dhaka."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, _ ->
                ToolResults.fromJson(executeGetCurrentTime(args))
            },
        ),
        managedTool(
            name = "get_device_info",
            description = "Returns Android device information and battery status, or both. Use when the user asks about device details, battery charge, or storage.",
            parameters = ToolParameters(
                properties = mapOf(
                    "category" to ToolProperty(
                        type = "string",
                        description = "Information category.",
                        enum = listOf("device", "battery", "all"),
                    ),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                ToolResults.fromJson(executeGetDeviceInfo(args, environment.appContext))
            },
        ),
        managedTool(
            name = "control_flashlight",
            description = "Turns the camera flashlight on or off, or checks its current state. Use when the user explicitly asks about the flashlight or torch.",
            parameters = ToolParameters(
                properties = mapOf("operation" to switchOperation),
                required = listOf("operation"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                ToolResults.fromJson(toggle("control_flashlight", args) { action ->
                    executeFlashlightControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), action),
                        environment.appContext,
                    )
                })
            },
        ),
        managedTool(
            name = "control_bluetooth",
            description = "Turns Bluetooth on or off, or checks its current state. Use when the user explicitly asks about Bluetooth. Android may open the Bluetooth settings panel when direct switching needs user confirmation.",
            parameters = ToolParameters(
                properties = mapOf("operation" to switchOperation),
                required = listOf("operation"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                ToolResults.fromJson(toggle("control_bluetooth", args) { action ->
                    executeBluetoothControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), action),
                        environment.appContext,
                    )
                })
            },
        ),
        managedTool(
            name = "control_wifi",
            description = "Turns Wi-Fi on or off, or checks its current state. Use when the user explicitly asks about Wi-Fi or the internet connection. Android may open the Wi-Fi settings panel when direct switching needs user confirmation.",
            parameters = ToolParameters(
                properties = mapOf("operation" to switchOperation),
                required = listOf("operation"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                ToolResults.fromJson(toggle("control_wifi", args) { action ->
                    executeWifiControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), action),
                        environment.appContext,
                    )
                })
            },
        ),
        managedTool(
            name = "check_app_installed",
            description = "Checks whether an app is installed on the device by display name or exact package name. Use when the user asks whether an app is installed.",
            parameters = ToolParameters(
                properties = mapOf(
                    "app_name" to ToolProperty("string", "Display or common app name."),
                    "package_name" to ToolProperty("string", "Exact Android package name."),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            execute = { args, environment ->
                ToolResults.fromJson(
                    AppToolExecutor.executeCheckAppInstalled(args, environment.appContext),
                )
            },
        ),
    )

    private suspend fun toggle(
        toolName: String,
        args: JsonObject,
        block: suspend (action: String) -> JsonObject,
    ): JsonObject {
        val operation = ToolJson.stringValue(args, "operation")?.trim()?.lowercase()
            ?: return errorJson("'operation' must be one of turn_on, turn_off, check_status.")
        if (operation !in setOf("turn_on", "turn_off", "check_status")) {
            return errorJson("'$operation' is not a valid $toolName operation. Use turn_on, turn_off, or check_status.")
        }
        return block(operation)
    }

    private fun errorJson(message: String): JsonObject = buildJsonObject {
        put("success", JsonPrimitive(false))
        put("error", JsonPrimitive(message))
    }
}
