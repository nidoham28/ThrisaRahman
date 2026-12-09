package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.definition.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val DEVICE_MANAGEMENT_TOOL_NAME = "device_management"

fun deviceManagementToolSpec(): ToolSpec = toolSpec(
    name = DEVICE_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Reads current time and device information, controls device switches, and checks whether an app is installed.",
        trigger = "The user asks for the current time, device or battery details, a flashlight/Wi-Fi/Bluetooth change, or whether an app is installed.",
        notFor = "Do not change a device switch unless the user asks. Do not claim a switch changed when Android reports that user confirmation is still required.",
        prerequisite = "Set `action` to the requested capability. For switch actions, set `operation` to `turn_on`, `turn_off`, or `check_status`. For app checks, supply `app_name` or `package_name`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Device capability to run.")
                putJsonArray("enum") {
                    add("get_current_time")
                    add("get_device_info")
                    add("control_flashlight")
                    add("control_bluetooth")
                    add("control_wifi")
                    add("check_app_installed")
                }
            }
            putJsonObject("timezone") {
                put("type", "string")
                put("description", "Optional IANA timezone for get_current_time; defaults to Asia/Dhaka.")
            }
            putJsonObject("category") {
                put("type", "string")
                put("description", "get_device_info category: device, battery, or all.")
                putJsonArray("enum") {
                    add("device")
                    add("battery")
                    add("all")
                }
                put("default", "all")
            }
            putJsonObject("operation") {
                put("type", "string")
                put("description", "Switch operation for control_flashlight, control_bluetooth, or control_wifi.")
                putJsonArray("enum") {
                    add("turn_on")
                    add("turn_off")
                    add("check_status")
                }
            }
            putJsonObject("app_name") {
                put("type", "string")
                put("description", "Display or common app name for check_app_installed.")
                put("minLength", 1)
            }
            putJsonObject("package_name") {
                put("type", "string")
                put("description", "Exact Android package name for check_app_installed.")
                put("minLength", 1)
            }
        }
        putJsonArray("required") { add("action") }
    },
)
