package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val MULTIMEDIA_MANAGEMENT_TOOL_NAME = "multimedia_management"

@Suppress("EnumEntryName")
@Serializable
enum class MultimediaAction {
    @SerialName("search_stream") search_stream,
    @SerialName("get_stream_info") get_stream_info,
    @SerialName("play_stream_audio") play_stream_audio,
    @SerialName("play_stream_video") play_stream_video,
    @SerialName("control_stream_playback") control_stream_playback,
    @SerialName("media_playback_control") media_playback_control,
    @SerialName("media_volume_control") media_volume_control,
    @SerialName("get_media_status") get_media_status,
}

@Suppress("EnumEntryName")
@Serializable
enum class StreamKind {
    @SerialName("all") all,
    @SerialName("videos") videos,
    @SerialName("channels") channels,
    @SerialName("playlists") playlists,
}

@Suppress("EnumEntryName")
@Serializable
enum class MultimediaOperation {
    @SerialName("status") status,
    @SerialName("play") play,
    @SerialName("pause") pause,
    @SerialName("toggle_play_pause") toggle_play_pause,
    @SerialName("stop") stop,
    @SerialName("next_track") next_track,
    @SerialName("previous_track") previous_track,
    @SerialName("fast_forward") fast_forward,
    @SerialName("rewind") rewind,
    @SerialName("raise") raise,
    @SerialName("lower") lower,
    @SerialName("set_level") set_level,
    @SerialName("mute") mute,
    @SerialName("unmute") unmute,
    @SerialName("get") get,
}

@Serializable
data class MultimediaManagementArgs(
    @property:LLMDescription("Media capability to run.")
    val action: MultimediaAction,
    @property:LLMDescription("Stream search text or the text used to pick the first matching stream.")
    val query: String? = null,
    @property:LLMDescription("Stream watch URL or 11-character video ID for stream information or playback.")
    val video: String? = null,
    @property:LLMDescription("Result content type for search_stream.")
    val kind: StreamKind? = null,
    @property:LLMDescription("Maximum number of stream search results.")
    val limit: Int? = null,
    @property:LLMDescription("Playback command or media volume operation for the selected action.")
    val operation: MultimediaOperation? = null,
    @property:LLMDescription("Seek duration for fast_forward or rewind, from 5 to 120 seconds.")
    val seconds: Int? = null,
    @property:LLMDescription("Target media volume percentage for set_level.")
    val level_percent: Int? = null,
    @property:LLMDescription("Number of media volume steps for raise or lower.")
    val steps: Int? = null,
)

fun multimediaManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = MULTIMEDIA_MANAGEMENT_TOOL_NAME,
        description = """
            - **Purpose:** Searches, inspects and plays streams, controls current playback, adjusts media volume, and reports media status.
            - **Mandatory trigger:** The user asks to find or play a stream, control active media, change or inspect media volume, or check playback status.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Use `phone_control` to open an app or control the phone alert.
            - **Prerequisites:** Set `action` to `search_stream`, `get_stream_info`, `play_stream_audio`, `play_stream_video`, `control_stream_playback`, `media_playback_control`, `media_volume_control`, or `get_media_status`. Stream playback and media changes use the matching arguments.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Media capability to run. One of: search_stream, get_stream_info, play_stream_audio, play_stream_video, control_stream_playback, media_playback_control, media_volume_control, get_media_status."),
                "query" to ToolProperty("string", "Stream search text or the text used to pick the first matching stream."),
                "video" to ToolProperty("string", "Stream watch URL or 11-character video ID for stream information or playback."),
                "kind" to ToolProperty("string", "Result content type for search_stream. One of: all, videos, channels, playlists."),
                "limit" to ToolProperty("integer", "Maximum number of stream search results."),
                "operation" to ToolProperty("string", "Playback command or media volume operation for the selected action. One of: status, play, pause, toggle_play_pause, stop, next_track, previous_track, fast_forward, rewind, raise, lower, set_level, mute, unmute, get."),
                "seconds" to ToolProperty("integer", "Seek duration for fast_forward or rewind, from 5 to 120 seconds."),
                "level_percent" to ToolProperty("integer", "Target media volume percentage for set_level."),
                "steps" to ToolProperty("integer", "Number of media volume steps for raise or lower."),
            ),
            required = listOf("action"),
        ),
    ),
)
