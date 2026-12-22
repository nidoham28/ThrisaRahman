package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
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

fun multimediaManagementToolBlueprint(): ToolBlueprint = toolBlueprint<MultimediaManagementArgs>(
    name = MULTIMEDIA_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Searches, inspects and plays streams, controls current playback, adjusts media volume, and reports media status.",
        trigger = "The user asks to find or play a stream, control active media, change or inspect media volume, or check playback status.",
        notFor = "Use `phone_control` to open an app or control the phone alert.",
        prerequisite = "Set `action` to `search_stream`, `get_stream_info`, `play_stream_audio`, `play_stream_video`, `control_stream_playback`, `media_playback_control`, `media_volume_control`, or `get_media_status`. Stream playback and media changes use the matching arguments.",
    ),
)
