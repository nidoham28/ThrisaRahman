package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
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

fun deviceManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = DEVICE_MANAGEMENT_TOOL_NAME,
        description = """
            - **Purpose:** Reads current time and device information, controls device switches, and checks whether an app is installed.
            - **Mandatory trigger:** The user asks for the current time, device or battery details, a flashlight/Wi-Fi/Bluetooth change, or whether an app is installed.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Do not change a device switch unless the user asks. Do not claim a switch changed when Android reports that user confirmation is still required.
            - **Prerequisites:** Set `action` to the requested capability. For switch actions, set `operation` to `turn_on`, `turn_off`, or `check_status`. For app checks, supply `app_name` or `package_name`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Device capability to run. One of: get_current_time, get_device_info, control_flashlight, control_bluetooth, control_wifi, check_app_installed."),
                "timezone" to ToolProperty("string", "Optional IANA timezone for get_current_time; defaults to Asia/Dhaka."),
                "category" to ToolProperty("string", "get_device_info category. One of: device, battery, all."),
                "operation" to ToolProperty("string", "Switch operation for control_flashlight, control_bluetooth, or control_wifi. One of: turn_on, turn_off, check_status."),
                "app_name" to ToolProperty("string", "Display or common app name for check_app_installed."),
                "package_name" to ToolProperty("string", "Exact Android package name for check_app_installed."),
            ),
            required = listOf("action"),
        ),
    ),
)
