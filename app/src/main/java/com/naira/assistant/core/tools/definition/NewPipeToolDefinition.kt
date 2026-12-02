package com.naira.assistant.core.tools.definition

import com.naira.assistant.core.tools.ToolDefinition
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Function declarations backed by NewPipeExtractor (YouTube).
 *
 * These tools are read-only against YouTube except for
 * `play_youtube_audio`/`control_audio_playback`, which produce sound on this
 * device. None of them download a file to public storage.
 */

/** How many search results a single call returns when the caller says nothing. */
private const val DEFAULT_SEARCH_LIMIT = 8

/** Hard ceiling on search results per call: keeps the model's context bounded. */
private const val MAX_SEARCH_LIMIT = 20

fun searchYouTubeTool() = ToolDefinition(
    name = "search_youtube",
    description = universalToolDescription(
        purpose = "Searches YouTube and returns matching videos, channels, and playlists " +
                "with titles, ids, URLs, channels and durations.",
        trigger = "The user wants to find YouTube content, or a play request needs a video " +
                "picked from search results.",
        notFor = "Do not use to open a URL the user already gave (use `play_youtube_audio` or " +
                "`open_app`), to obtain a stream/audio URL (use `get_youtube_video_info`), or " +
                "to control playback (use `control_audio_playback`).",
        prerequisite = "A specific `query` is required. Results are YouTube only; never invent " +
                "titles, ids, or view counts that the result does not contain.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") {
                put("type", "string")
                put("description", "What to search for, e.g. the song title or a topic.")
                put("minLength", 1)
            }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "Maximum number of results to return.")
                put("minimum", 1)
                put("maximum", MAX_SEARCH_LIMIT)
                put("default", DEFAULT_SEARCH_LIMIT)
            }
            putJsonObject("kind") {
                put("type", "string")
                put("description", "Restrict results to one content type. Defaults to all.")
                put("default", "all")
                putJsonArray("enum") {
                    add(JsonPrimitive("all"))
                    add(JsonPrimitive("videos"))
                    add(JsonPrimitive("channels"))
                    add(JsonPrimitive("playlists"))
                }
            }
        }
        putJsonArray("required") { add(JsonPrimitive("query")) }
    },
    parallelizable = true,
)

fun getYouTubeVideoInfoTool() = ToolDefinition(
    name = "get_youtube_video_info",
    description = universalToolDescription(
        purpose = "Returns a video's title, channel, duration, view count, upload date, " +
                "description excerpt, thumbnail, and playable audio stream.",
        trigger = "The user asks for details about a specific YouTube video or link.",
        notFor = "Do not use to discover content (use `search_youtube`) or to start playback " +
                "(use `play_youtube_audio`). Never read a stream URL aloud.",
        prerequisite = "A `video` value (watch URL, share URL, or 11-character id) is " +
                "required. Live and premium-only videos may expose no audio stream; report " +
                "that instead of guessing.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("video") {
                put("type", "string")
                put("description", "YouTube watch/share URL or an 11-character video id.")
                put("minLength", 1)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("video")) }
    },
)

fun playYouTubeAudioTool() = ToolDefinition(
    name = "play_youtube_audio",
    description = universalToolDescription(
        purpose = "Starts audio-only playback of a YouTube video on this device and returns " +
                "what is playing.",
        trigger = "The user asks to play or listen to a song or video by name or link.",
        notFor = "Do not use for local files, other streaming apps, or system volume " +
                "(use `media_playback_control` and `media_volume_control`). Do not use it to " +
                "watch video (use `play_youtube_video`), and do not use it as a search: pass " +
                "`query` and let the tool pick, or search first.",
        prerequisite = "Provide `video` as a URL/id, or `query` to play the first search " +
                "result. Playback uses this device's media audio stream and replaces any " +
                "previous track. Report failure instead of claiming success.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("video") {
                put("type", "string")
                put("description", "YouTube watch/share URL or an 11-character video id.")
                put("minLength", 1)
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Search text used to pick the first video when `video` is " +
                        "not provided. Ignored when `video` is present.")
                put("minLength", 1)
            }
        }
        // Either field satisfies the request; the executor enforces "at least one".
        putJsonArray("required") {}
    },
)

fun playYouTubeVideoTool() = ToolDefinition(
    name = "play_youtube_video",
    description = universalToolDescription(
        purpose = "Opens a YouTube video in an in-app popup player with rewind 10 s, " +
                "play/pause and forward 10 s controls.",
        trigger = "The user asks to watch or show a video rather than just listen to it.",
        notFor = "Do not use for audio-only listening (use `play_youtube_audio`) or to look " +
                "for content (use `search_youtube`). Video is not shown in a notification.",
        prerequisite = "Provide `video` as a URL/id, or `query` to use the first search " +
                "result. The popup appears on the app's chat screen, so the user must be in " +
                "the app to see it; report playback failure instead of claiming success.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("video") {
                put("type", "string")
                put("description", "YouTube watch/share URL or an 11-character video id.")
                put("minLength", 1)
            }
            putJsonObject("query") {
                put("type", "string")
                put("description", "Search text used to pick the first video when `video` is " +
                        "not provided. Ignored when `video` is present.")
                put("minLength", 1)
            }
        }
        putJsonArray("required") {}
    },
)

fun controlAudioPlaybackTool() = ToolDefinition(
    name = "control_audio_playback",
    description = universalToolDescription(
        purpose = "Reports, pauses, resumes or stops the audio that `play_youtube_audio` started.",
        trigger = "The user asks what is playing, or asks to pause, resume, or stop the audio " +
                "this assistant started.",
        notFor = "Do not use for other apps' playback (use `media_playback_control`), for " +
                "volume (use `media_volume_control`), or for video (the popup has its own " +
                "controls).",
        prerequisite = "`action` must be status, pause, resume, or stop. Report honestly when " +
                "nothing is playing.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Report the current track, pause, resume, or stop playback.")
                putJsonArray("enum") {
                    add(JsonPrimitive("status"))
                    add(JsonPrimitive("pause"))
                    add(JsonPrimitive("resume"))
                    add(JsonPrimitive("stop"))
                }
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
    },
)
