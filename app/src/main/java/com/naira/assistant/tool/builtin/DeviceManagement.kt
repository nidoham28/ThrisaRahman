package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    @property:LLMDescription("Device capability to run.")
    val action: DeviceAction,
    @property:LLMDescription("Optional IANA timezone for get_current_time; defaults to Asia/Dhaka.")
    val timezone: String? = null,
    @property:LLMDescription("get_device_info category: device, battery, or all.")
    val category: DeviceInfoCategory? = null,
    @property:LLMDescription("Switch operation for control_flashlight, control_bluetooth, or control_wifi.")
    val operation: DeviceSwitchOperation? = null,
    @property:LLMDescription("Display or common app name for check_app_installed.")
    val app_name: String? = null,
    @property:LLMDescription("Exact Android package name for check_app_installed.")
    val package_name: String? = null,
)

fun deviceManagementToolBlueprint(): ToolBlueprint = toolBlueprint<DeviceManagementArgs>(
    name = DEVICE_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Reads current time and device information, controls device switches, and checks whether an app is installed.",
        trigger = "The user asks for the current time, device or battery details, a flashlight/Wi-Fi/Bluetooth change, or whether an app is installed.",
        notFor = "Do not change a device switch unless the user asks. Do not claim a switch changed when Android reports that user confirmation is still required.",
        prerequisite = "Set `action` to the requested capability. For switch actions, set `operation` to `turn_on`, `turn_off`, or `check_status`. For app checks, supply `app_name` or `package_name`.",
    ),
)
