package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeGetMediaStatus
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaPlaybackControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaVolumeControl
import com.naira.assistant.core.tools.executor.StreamToolExecutor
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Stream search/playback and media controls, each as its own independent tool. */
object MultimediaManagement : ToolManagement() {

    private val playbackOperation = ToolProperty(
        type = "string",
        description = "Playback command to send to the active media app.",
        enum = listOf(
            "play", "pause", "toggle_play_pause", "stop", "next_track",
            "previous_track", "fast_forward", "rewind",
        ),
    )
    private val volumeOperation = ToolProperty(
        type = "string",
        description = "Media volume operation.",
        enum = listOf("raise", "lower", "set_level", "mute", "unmute", "get"),
    )
    private val streamPlaybackOperation = ToolProperty(
        type = "string",
        description = "Stream playback command.",
        enum = listOf("status", "pause", "resume", "stop"),
    )

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "search_stream",
            description = "Searches YouTube for streams and returns matching videos, channels, or playlists. Use when the user asks to find a video or stream to watch or listen to.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Stream search text."),
                    "kind" to ToolProperty(
                        type = "string",
                        description = "Result content type.",
                        enum = listOf("all", "videos", "channels", "playlists"),
                    ),
                    "limit" to ToolProperty("integer", "Maximum number of search results (1-20)."),
                ),
                required = listOf("query"),
            ),
            ioBound = true,
            execute = { args, _ ->
                ToolResults.fromJson(StreamToolExecutor.executeSearch(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "get_stream_info",
            description = "Returns details for one YouTube video or stream, including title, channel, duration, and available audio. Use when the user asks about a specific video link or ID.",
            parameters = ToolParameters(
                properties = mapOf(
                    "video" to ToolProperty("string", "YouTube watch URL or 11-character video ID."),
                ),
                required = listOf("video"),
            ),
            ioBound = true,
            execute = { args, _ ->
                ToolResults.fromJson(StreamToolExecutor.executeVideoInfo(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "play_stream_audio",
            description = "Plays the audio of a YouTube video in the background with media controls. Use when the user asks to listen to or play a song, video, or stream audio. Provide a video URL/ID or a search query.",
            parameters = ToolParameters(
                properties = mapOf(
                    "video" to ToolProperty("string", "YouTube watch URL or video ID."),
                    "query" to ToolProperty("string", "Search text used to pick the first matching video."),
                ),
            ),
            ioBound = true,
            execute = { args, _ ->
                ToolResults.fromJson(StreamToolExecutor.executePlayAudio(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "play_stream_video",
            description = "Opens a YouTube video in the in-app video player popup. Use when the user asks to watch a video. Provide a video URL/ID or a search query.",
            parameters = ToolParameters(
                properties = mapOf(
                    "video" to ToolProperty("string", "YouTube watch URL or video ID."),
                    "query" to ToolProperty("string", "Search text used to pick the first matching video."),
                ),
            ),
            ioBound = true,
            execute = { args, _ ->
                ToolResults.fromJson(StreamToolExecutor.executePlayVideo(ToolJson.actionArgs(args)))
            },
        ),
        managedTool(
            name = "control_stream_playback",
            description = "Checks, pauses, resumes, or stops the stream currently playing in Naira's own audio player. Use when the user asks about or controls the assistant's stream playback.",
            parameters = ToolParameters(
                properties = mapOf("operation" to streamPlaybackOperation),
                required = listOf("operation"),
            ),
            ioBound = true,
            execute = { args, _ ->
                val operation = ToolJson.stringValue(args, "operation")?.trim()?.lowercase()
                    ?: return@managedTool ToolResults.fromJson(errorJson("'operation' must be status, pause, resume, or stop."))
                ToolResults.fromJson(
                    StreamToolExecutor.executeControlAudio(
                        ToolJson.withAction(ToolJson.actionArgs(args), operation),
                    ),
                )
            },
        ),
        managedTool(
            name = "media_playback_control",
            description = "Sends playback commands to the active media app: play, pause, toggle, stop, next/previous track, or seek. Use when the user asks to control music or media playback in another app.",
            parameters = ToolParameters(
                properties = mapOf(
                    "operation" to playbackOperation,
                    "seconds" to ToolProperty("integer", "Seek duration for fast_forward or rewind, from 5 to 120 seconds."),
                ),
                required = listOf("operation"),
            ),
            ioBound = true,
            execute = { args, environment ->
                val operation = ToolJson.stringValue(args, "operation")?.trim()?.lowercase()
                    ?: return@managedTool ToolResults.fromJson(errorJson("'operation' must be a playback command."))
                ToolResults.fromJson(
                    executeMediaPlaybackControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), operation),
                        environment.appContext,
                    ),
                )
            },
        ),
        managedTool(
            name = "media_volume_control",
            description = "Raises, lowers, sets, mutes, unmutes, or reads the device's media volume. Use when the user asks to change or check the volume.",
            parameters = ToolParameters(
                properties = mapOf(
                    "operation" to volumeOperation,
                    "level_percent" to ToolProperty("integer", "Target media volume percentage (0-100) for set_level."),
                    "steps" to ToolProperty("integer", "Number of steps for raise or lower (1-15)."),
                ),
                required = listOf("operation"),
            ),
            ioBound = true,
            execute = { args, environment ->
                val operation = ToolJson.stringValue(args, "operation")?.trim()?.lowercase()
                    ?: return@managedTool ToolResults.fromJson(errorJson("'operation' must be a volume operation."))
                ToolResults.fromJson(
                    executeMediaVolumeControl(
                        ToolJson.withAction(ToolJson.actionArgs(args), operation),
                        environment.appContext,
                    ),
                )
            },
        ),
        managedTool(
            name = "get_media_status",
            description = "Reports the device's current media status: whether music is active, ringer mode, and media volume. Use when the user asks what is playing or about the media state.",
            parameters = ToolParameters(),
            ioBound = true,
            execute = { _, environment ->
                ToolResults.fromJson(executeGetMediaStatus(environment.appContext))
            },
        ),
    )

    private fun errorJson(message: String) = kotlinx.serialization.json.buildJsonObject {
        put("success", kotlinx.serialization.json.JsonPrimitive(false))
        put("error", kotlinx.serialization.json.JsonPrimitive(message))
    }
}
