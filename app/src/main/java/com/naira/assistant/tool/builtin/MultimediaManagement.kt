package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.definition.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val MULTIMEDIA_MANAGEMENT_TOOL_NAME = "multimedia_management"

fun multimediaManagementToolSpec(): ToolSpec = toolSpec(
    name = MULTIMEDIA_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Controls current media playback, reads or adjusts media volume, and reports media status.",
        trigger = "The user asks to control active media, change or inspect media volume, or check playback status.",
        notFor = "Use `phone_control` to open an app or control the phone alert. Use the YouTube tools to find or start a specific YouTube item.",
        prerequisite = "Set `action` to `media_playback_control`, `media_volume_control`, or `get_media_status`. Playback and volume changes also require `operation`.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Media capability to run.")
                putJsonArray("enum") {
                    add("media_playback_control")
                    add("media_volume_control")
                    add("get_media_status")
                }
            }
            putJsonObject("operation") {
                put("type", "string")
                put("description", "Playback command or media volume operation for the selected action.")
                putJsonArray("enum") {
                    add("play")
                    add("pause")
                    add("toggle_play_pause")
                    add("stop")
                    add("next_track")
                    add("previous_track")
                    add("fast_forward")
                    add("rewind")
                    add("raise")
                    add("lower")
                    add("set_level")
                    add("mute")
                    add("unmute")
                    add("get")
                }
            }
            putJsonObject("seconds") {
                put("type", "integer")
                put("description", "Seek duration for fast_forward or rewind, from 5 to 120 seconds.")
                put("minimum", 5)
                put("maximum", 120)
                put("default", 10)
            }
            putJsonObject("level_percent") {
                put("type", "integer")
                put("description", "Target media volume percentage for set_level.")
                put("minimum", 0)
                put("maximum", 100)
            }
            putJsonObject("steps") {
                put("type", "integer")
                put("description", "Number of media volume steps for raise or lower.")
                put("minimum", 1)
                put("maximum", 15)
                put("default", 1)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
