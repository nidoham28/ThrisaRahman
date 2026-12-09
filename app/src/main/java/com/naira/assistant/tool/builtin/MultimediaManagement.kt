package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.universalToolDescription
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
        purpose = "Searches, inspects and plays streams, controls current playback, adjusts media volume, and reports media status.",
        trigger = "The user asks to find or play a stream, control active media, change or inspect media volume, or check playback status.",
        notFor = "Use `phone_control` to open an app or control the phone alert.",
        prerequisite = "Set `action` to `search_stream`, `get_stream_info`, `play_stream_audio`, `play_stream_video`, `control_stream_playback`, `media_playback_control`, `media_volume_control`, or `get_media_status`. Stream playback and media changes use the matching arguments.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Media capability to run.")
                putJsonArray("enum") {
                    add("search_stream")
                    add("get_stream_info")
                    add("play_stream_audio")
                    add("play_stream_video")
                    add("control_stream_playback")
                    add("media_playback_control")
                    add("media_volume_control")
                    add("get_media_status")
                }
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Stream search text or the text used to pick the first matching stream.")
                put("minLength", 1)
            }
            putJsonObject("video") {
                put("type", "string")
                put("description", "Stream watch URL or 11-character video ID for stream information or playback.")
                put("minLength", 1)
            }
            putJsonObject("kind") {
                put("type", "string")
                put("description", "Result content type for search_stream.")
                put("default", "all")
                putJsonArray("enum") {
                    add("all")
                    add("videos")
                    add("channels")
                    add("playlists")
                }
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "Maximum number of stream search results.")
                put("minimum", 1)
                put("maximum", 20)
                put("default", 8)
            }
            putJsonObject("operation") {
                put("type", "string")
                put("description", "Playback command or media volume operation for the selected action.")
                putJsonArray("enum") {
                    add("status")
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
