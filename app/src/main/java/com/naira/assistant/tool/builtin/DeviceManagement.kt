package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeBluetoothControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeFlashlightControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeWifiControl
import com.naira.assistant.core.tools.executor.DeviceToolExecutor.executeGetDeviceInfo
import com.naira.assistant.core.tools.executor.TimeToolExecutor.executeGetCurrentTime
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

const val DEVICE_MANAGEMENT_TOOL_NAME = "device_management"

@Suppress("EnumEntryName")
@Serializable
enum class DeviceAction {
    @SerialName("get_current_time") get_current_time,
    @SerialName("get_device_info") get_device_info,
    @SerialName("control_flashlight") control_flashlight,
    @SerialName("control_bluetooth") control_bluetooth,
    @SerialName("control_wifi") control_wifi,
    @SerialName("check_app_installed") check_app_installed,
}

@Suppress("EnumEntryName")
@Serializable
enum class DeviceInfoCategory {
    @SerialName("device") device,
    @SerialName("battery") battery,
    @SerialName("all") all,
}

@Suppress("EnumEntryName")
@Serializable
enum class DeviceSwitchOperation {
    @SerialName("turn_on") turn_on,
    @SerialName("turn_off") turn_off,
    @SerialName("check_status") check_status,
}

@Serializable
data class DeviceManagementArgs(
    val action: DeviceAction,
    val timezone: String? = null,
    val category: DeviceInfoCategory? = null,
    val operation: DeviceSwitchOperation? = null,
    val app_name: String? = null,
    val package_name: String? = null,
)

/** Time, device info, switches and app-install checks. */
object DeviceManagement : ToolManagement() {

    override val name: String = DEVICE_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Reads current time and device information, controls device switches, and checks whether an app is installed. Use when the user asks for the current time, device or battery details, a flashlight/Wi-Fi/Bluetooth change, or whether an app is installed. Set action to the requested capability; for switch actions set operation to turn_on, turn_off, or check_status, and for app checks supply app_name or package_name. Do not change a device switch unless the user asks, and do not claim a switch changed when Android reports that user confirmation is still required."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Device capability to run. One of: get_current_time, get_device_info, control_flashlight, control_bluetooth, control_wifi, check_app_installed."),
            "timezone" to ToolProperty("string", "Optional IANA timezone for get_current_time; defaults to Asia/Dhaka."),
            "category" to ToolProperty("string", "get_device_info category. One of: device, battery, all."),
            "operation" to ToolProperty("string", "Switch operation for control_flashlight, control_bluetooth, or control_wifi. One of: turn_on, turn_off, check_status."),
            "app_name" to ToolProperty("string", "Display or common app name for check_app_installed."),
            "package_name" to ToolProperty("string", "Exact Android package name for check_app_installed."),
        ),
        required = listOf("action"),
    )

    override val settingsPermissionRequired: Boolean = true

    override val ioBound: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid device management action is required.")
                },
            )
        val actionArgs = ToolJson.actionArgs(
            args,
            useOperation = action in setOf(
                "control_flashlight",
                "control_bluetooth",
                "control_wifi",
            ),
        )
        val context = environment.appContext
        val response = when (action) {
            "get_current_time" -> executeGetCurrentTime(actionArgs)
            "get_device_info" -> executeGetDeviceInfo(actionArgs, context)
            "control_flashlight" -> executeFlashlightControl(actionArgs, context)
            "control_bluetooth" -> executeBluetoothControl(actionArgs, context)
            "control_wifi" -> executeWifiControl(actionArgs, context)
            "check_app_installed" -> com.naira.assistant.core.tools.executor.AppToolExecutor
                .executeCheckAppInstalled(actionArgs, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown device management action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }
}
