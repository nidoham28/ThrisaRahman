package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeGetMediaStatus
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaPlaybackControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaVolumeControl
import com.naira.assistant.core.tools.executor.StreamToolExecutor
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
    val action: MultimediaAction,
    val query: String? = null,
    val video: String? = null,
    val kind: StreamKind? = null,
    val limit: Int? = null,
    val operation: MultimediaOperation? = null,
    val seconds: Int? = null,
    val level_percent: Int? = null,
    val steps: Int? = null,
)

/** Stream search/playback and media volume/status controls. */
object MultimediaManagement : ToolManagement() {

    override val name: String = MULTIMEDIA_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Searches, inspects and plays streams, controls current playback, adjusts media volume, and reports media status. Use when the user asks to find or play a stream, control active media, change or inspect media volume, or check playback status. Set action to search_stream, get_stream_info, play_stream_audio, play_stream_video, control_stream_playback, media_playback_control, media_volume_control, or get_media_status, with matching arguments. Use phone_control to open an app or control the phone alert."

    override val parameters: ToolParameters = ToolParameters(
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
    )

    override val ioBound: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val context = environment.appContext
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid multimedia management action is required.")
                },
            )
        val actionArgs = ToolJson.actionArgs(
            args,
            useOperation = action in setOf(
                "media_playback_control",
                "media_volume_control",
                "control_stream_playback",
            ),
        )
        val response = when (action) {
            "media_playback_control" -> executeMediaPlaybackControl(actionArgs, context)
            "media_volume_control" -> executeMediaVolumeControl(actionArgs, context)
            "get_media_status" -> executeGetMediaStatus(context)
            "search_stream" -> StreamToolExecutor.executeSearch(args)
            "get_stream_info" -> StreamToolExecutor.executeVideoInfo(args)
            "play_stream_audio" -> StreamToolExecutor.executePlayAudio(args)
            "play_stream_video" -> StreamToolExecutor.executePlayVideo(args)
            "control_stream_playback" -> StreamToolExecutor.executeControlAudio(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown multimedia management action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }
}
