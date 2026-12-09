
package com.naira.assistant.core.tools.definition

import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.*

fun timeTool() = toolSpec(
    name = "get_current_time",
    description = universalToolDescription(
        purpose = "Returns the current date and time for an IANA timezone; defaults to `Asia/Dhaka`.",
        trigger = "The user asks for the current time/date, a specific timezone is needed, or the available timestamp may be stale.",
        notFor = "Do not call again when the contextual timestamp is sufficient; use `reminder_management` for reminders, `calendar_management` for calendar events, or `todo_management` for tasks.",
        prerequisite = "Provide a valid IANA timezone when requested; otherwise `Asia/Dhaka` is used.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("timezone") {
                put("type", "string")
                put(
                    "description",
                    "Optional IANA timezone (for example, Asia/Dhaka). Default: Asia/Dhaka."
                )
                put("default", "Asia/Dhaka")
            }
        }
    },
)

fun deviceInfoTool() = toolSpec(
    name = "get_device_info",
    description = universalToolDescription(
        purpose = "Returns device/Android or battery information reported by the device.",
        trigger = "The user asks for device, Android-version, or battery details.",
        notFor = "Use `control_flashlight`, `control_bluetooth`, or `control_wifi` to change those settings; never infer unavailable battery-health data.",
        prerequisite = "Choose `device`, `battery`, or `all` with `category`; the default is `all`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("category") {
                put("type", "string")
                put(
                    "description",
                    "device = hardware/Android; battery = battery; all = both. Default: all."
                )
                putJsonArray("enum") {
                    add("device")
                    add("battery")
                    add("all")
                }
                put("default", "all")
            }
        }
    },
)
