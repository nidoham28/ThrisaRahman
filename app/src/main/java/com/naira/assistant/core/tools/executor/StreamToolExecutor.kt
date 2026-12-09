package com.naira.assistant.core.tools.executor

import com.naira.assistant.core.notify.AppVisibilityTracker
import com.naira.assistant.core.sound.AppMediaPlayer
import com.naira.assistant.core.sound.VideoPlaybackController
import com.naira.assistant.tool.CommandExecution.jsonStringArg
import com.naira.assistant.core.util.canonicalWatchUrl
import com.naira.assistant.core.util.extractYouTubeVideoId
import com.naira.assistant.core.util.formatDurationText
import com.naira.assistant.core.util.looksLikeYouTubeUrl
import com.naira.assistant.domain.FunctionCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * Executes stream operations used by `multimedia_management`: search, stream
 * information, audio/video playback and stream playback control.
 *
 * Every network/parse call runs on [Dispatchers.IO]; NewPipeExtractor is a
 * blocking library. Extraction failures are mapped to conditions the user can
 * act on (private, age-restricted, geo-blocked, premium, rate limited) instead
 * of a single generic message.
 *
 * Playback resolves an audio-only stream on purpose: it is roughly a tenth of
 * the bytes of a video stream and needs no video codec the device might lack.
 */
object StreamToolExecutor {

    private const val DEFAULT_SEARCH_LIMIT = 8
    private const val MIN_SEARCH_LIMIT = 1
    private const val MAX_SEARCH_LIMIT = 20

    /** Upper bound on a description excerpt, so one long video cannot flood the context. */
    private const val MAX_DESCRIPTION_CHARS = 600

    /**
     * Preferred minimum height for the popup's video stream. Small screens gain
     * nothing above this, and a larger rendition only costs bandwidth.
     */
    private const val MIN_VIDEO_HEIGHT = 360

    /** HTML entities YouTube uses in titles and descriptions. */
    private val TITLE_ENTITIES = listOf(
        "&amp;" to "&",
        "&quot;" to "\"",
        "&#39;" to "'",
        "&apos;" to "'",
        "&lt;" to "<",
        "&gt;" to ">",
    )

    /**
     * YouTube titles arrive HTML-encoded (`&amp;`, `&#39;`). The entity table is
     * applied here rather than `Html.fromHtml` so the output is identical on
     * every API level and never depends on `fromHtml` behaviour.
     */
    private fun cleanTitle(raw: String?): String {
        var decoded = raw?.trim().orEmpty()
        for ((entity, replacement) in TITLE_ENTITIES) {
            decoded = decoded.replace(entity, replacement)
        }
        return decoded
    }

    private fun error(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }

    /**
     * Turns an extraction failure into something the user can act on.
     *
     * Every branch names a real cause: "it failed" gives the model nothing to
     * say and the user nothing to change.
     */
    private fun describeFailure(throwable: Throwable, action: String): String = when (throwable) {
        is PrivateContentException -> "This video is private, so it cannot be $action."
        is AgeRestrictedContentException ->
            "This video is age-restricted and YouTube blocks signed-out access to it."
        is GeographicRestrictionException -> "This video is not available in your region."
        is PaidContentException -> "This video requires a paid YouTube membership."
        is ContentNotAvailableException ->
            "YouTube reports this content as unavailable or removed."
        is ReCaptchaException ->
            "YouTube asked for a bot check. Try again in a few minutes."
        else -> "Could not $action: ${throwable.message ?: "unexpected error"}"
    }

    /**
     * Picks the audio-only stream to play: the highest-bitrate stream that has a
     * direct URL.
     *
     * Live streams only offer an HLS manifest, which the platform
     * [android.media.MediaPlayer] cannot consume, so they are rejected here
     * instead of being started and left silent.
     */
    private fun bestAudioStream(info: StreamInfo): AudioStream? =
        info.audioStreams.orEmpty()
            .filter { stream -> !stream.url.isNullOrBlank() }
            .maxByOrNull { stream -> stream.averageBitrate }

    /**
     * Picks a *muxed* video stream (audio + video in one file) for the popup.
     *
     * `VideoView` can only play a single progressive URL, so the video-only DASH
     * renditions are unusable here: they carry no audio track. Among muxed
     * streams the lowest resolution that is still ≥ 360p is preferred, because
     * the popup is small and a huge rendition only wastes bandwidth and decoder
     * time on a phone.
     */
    private fun bestVideoStream(info: StreamInfo): VideoStream? {
        val muxed = info.videoStreams.orEmpty()
            .filter { stream -> !stream.url.isNullOrBlank() && !stream.isVideoOnly }
        if (muxed.isEmpty()) return null
        return muxed.sortedBy { stream -> resolutionHeight(stream) }
            .firstOrNull { stream -> resolutionHeight(stream) >= MIN_VIDEO_HEIGHT }
            ?: muxed.minByOrNull { stream -> resolutionHeight(stream) }
    }

    /** Parses the vertical resolution out of an extractor resolution label (`720p60`). */
    private fun resolutionHeight(stream: VideoStream): Int {
        val raw = stream.resolution.orEmpty()
        return raw.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }

    // ------------------------------------------------------------------
    // search_stream
    // ------------------------------------------------------------------

    suspend fun executeSearch(call: FunctionCall): JsonObject {
        val query = jsonStringArg(call, "query")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return error("Provide a search `query`.")

        val limitArg = call.args["limit"]
        val limit = if (limitArg == null) {
            DEFAULT_SEARCH_LIMIT
        } else {
            limitArg.jsonPrimitive.intOrNull
                ?.takeIf { it in MIN_SEARCH_LIMIT..MAX_SEARCH_LIMIT }
                ?: return error("`limit` must be an integer between 1 and $MAX_SEARCH_LIMIT.")
        }

        val contentFilter = searchContentFilter(jsonStringArg(call, "kind"))
            ?: return error("`kind` must be all, videos, channels, or playlists.")

        val info = withContext(Dispatchers.IO) {
            runCatching {
                val service = ServiceList.YouTube
                val queryHandler = service.searchQHFactory.fromQuery(
                    query,
                    listOf(contentFilter),
                    // An empty sort filter keeps YouTube's relevance ranking.
                    "",
                )
                SearchInfo.getInfo(service, queryHandler)
            }
        }.getOrElse { throwable ->
            return error(describeFailure(throwable, "search YouTube"))
        }

        return buildJsonObject {
            put("success", true)
            put("action", "search_stream")
            put("query", query)
            put("limit", limit)

            info.searchSuggestion?.takeIf { it.isNotBlank() }?.let {
                put("suggested_query", it)
            }
            put("corrected_query", info.isCorrectedSearch)

            val items = info.relatedItems.orEmpty()
                .mapNotNull(::searchItemJson)
                .take(limit)
            put("count", items.size)
            putJsonArray("results") { items.forEach { item -> add(item) } }

            if (items.isEmpty()) {
                put(
                    "note",
                    "YouTube returned no matching items. Refine the query or drop the " +
                            "`kind` restriction.",
                )
            }
        }
    }

    /** Maps the tool's `kind` value onto the extractor's content-filter constant. */
    private fun searchContentFilter(kind: String?): String? =
        when (kind?.trim()?.lowercase() ?: "all") {
            "all" -> YoutubeSearchQueryHandlerFactory.ALL
            "videos" -> YoutubeSearchQueryHandlerFactory.VIDEOS
            "channels" -> YoutubeSearchQueryHandlerFactory.CHANNELS
            "playlists" -> YoutubeSearchQueryHandlerFactory.PLAYLISTS
            else -> null
        }

    /** One search result as JSON, or null for item kinds this tool does not expose. */
    private fun searchItemJson(item: InfoItem): JsonObject? = when (item) {
        is StreamInfoItem -> buildJsonObject {
            put("type", "video")
            put("title", cleanTitle(item.name))
            put("video_id", extractYouTubeVideoId(item.url).orEmpty())
            put("url", item.url)
            item.uploaderName?.takeIf { it.isNotBlank() }?.let { put("channel", it) }
            formatDurationText(item.duration).takeIf { it.isNotEmpty() }?.let {
                put("duration", it)
            }
            item.viewCount.takeIf { it > 0 }?.let { put("view_count", it) }
        }

        is ChannelInfoItem -> buildJsonObject {
            put("type", "channel")
            put("title", cleanTitle(item.name))
            put("url", item.url)
            item.description?.takeIf { it.isNotBlank() }?.let {
                put("description", it.take(MAX_DESCRIPTION_CHARS))
            }
            item.subscriberCount.takeIf { it > 0 }?.let { put("subscribers", it) }
            item.streamCount.takeIf { it > 0 }?.let { put("video_count", it) }
        }

        is PlaylistInfoItem -> buildJsonObject {
            put("type", "playlist")
            put("title", cleanTitle(item.name))
            put("url", item.url)
            item.uploaderName?.takeIf { it.isNotBlank() }?.let { put("channel", it) }
            item.streamCount.takeIf { it > 0 }?.let { put("video_count", it) }
        }

        else -> null
    }

    // ------------------------------------------------------------------
    // get_stream_info
    // ------------------------------------------------------------------

    suspend fun executeVideoInfo(call: FunctionCall): JsonObject {
        val videoArg = jsonStringArg(call, "video")
            ?: return error("Provide a YouTube `video` URL or id.")

        val url = canonicalWatchUrl(videoArg)
            ?: return error(
                "'$videoArg' is not a YouTube video URL or 11-character video id. " +
                        "Use `multimedia_management` with `action` `search_stream` to find the stream first.",
            )

        val info = withContext(Dispatchers.IO) {
            runCatching { StreamInfo.getInfo(ServiceList.YouTube, url) }
        }.getOrElse { throwable ->
            return error(describeFailure(throwable, "read that video"))
        }

        return buildJsonObject {
            put("success", true)
            put("action", "get_stream_info")
            put("video_id", info.id.orEmpty())
            put("url", info.url ?: url)
            put("title", cleanTitle(info.name))
            put("stream_type", info.streamType?.name.orEmpty())

            info.uploaderName?.takeIf { it.isNotBlank() }?.let { put("channel", it) }
            info.uploaderUrl?.takeIf { it.isNotBlank() }?.let { put("channel_url", it) }
            formatDurationText(info.duration).takeIf { it.isNotEmpty() }?.let {
                put("duration", it)
            }
            info.viewCount.takeIf { it > 0 }?.let { put("view_count", it) }
            info.likeCount.takeIf { it > 0 }?.let { put("like_count", it) }

            val uploaded = info.textualUploadDate?.takeIf { it.isNotBlank() }
                ?: runCatching { info.uploadDate?.offsetDateTime()?.toLocalDate()?.toString() }
                    .getOrNull()
            uploaded?.let { put("upload_date", it) }

            info.description?.content
                ?.takeIf { it.isNotBlank() }
                ?.let { put("description", it.take(MAX_DESCRIPTION_CHARS)) }

            info.thumbnails.orEmpty().firstOrNull()?.url?.let { put("thumbnail_url", it) }

            val audio = bestAudioStream(info)
            if (audio != null) {
                put("audio_available", true)
                put("audio_format", audio.format?.name.orEmpty())
                audio.averageBitrate.takeIf { it > 0 }?.let { put("audio_bitrate_kbps", it) }
                // Exposed because the user may want the stream outside Naira.
                put("audio_url", audio.url)
                put("audio_url_note", "Temporary stream URL; it expires.")
            } else {
                put("audio_available", false)
                put(
                    "note",
                    "No audio-only stream is exposed for this video (live, premium, or " +
                            "restricted content). Playback will not be possible.",
                )
            }
        }
    }

    // ------------------------------------------------------------------
    // play_stream_audio
    // ------------------------------------------------------------------

    suspend fun executePlayAudio(call: FunctionCall): JsonObject {
        val resolved = resolvePlayRequest(call) ?: return error(noSourceMessage())
        return startAudio(resolved)
    }

    // ------------------------------------------------------------------
    // play_stream_video
    // ------------------------------------------------------------------

    suspend fun executePlayVideo(call: FunctionCall): JsonObject {
        val resolved = resolvePlayRequest(call) ?: return error(noSourceMessage())

        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val info = StreamInfo.getInfo(ServiceList.YouTube, resolved.watchUrl)
                bestVideoStream(info)?.let { video -> info to video }
            }
        }.getOrElse { throwable ->
            return error(describeFailure(throwable, "prepare that video"))
        } ?: return error(
            "No video stream is exposed for '${resolved.titleHint ?: resolved.watchUrl}'. " +
                    "This usually means a live or premium video.",
        )

        val (info, video) = prepared
        val title = cleanTitle(info.name)
        val streamUrl = video.url?.takeIf { it.isNotBlank() }
            ?: return error("The video stream URL for '$title' was empty.")
        val channel = info.uploaderName?.takeIf { it.isNotBlank() }

        // Only one surface may play at a time: stop audio before the popup opens.
        AppMediaPlayer.stop()

        VideoPlaybackController.show(
            VideoPlaybackController.Request(
                title = title,
                channel = channel,
                videoId = info.id ?: extractYouTubeVideoId(resolved.watchUrl),
                streamUrl = streamUrl,
                watchUrl = info.url ?: resolved.watchUrl,
                durationMs = if (info.duration > 0) info.duration * 1000L else 0L,
            ),
        )

        return buildJsonObject {
            put("success", true)
            put("action", "play_stream_video")
            put("title", title)
            channel?.let { put("channel", it) }
            put("url", info.url ?: resolved.watchUrl)
            info.id?.let { put("video_id", it) }
            formatDurationText(info.duration).takeIf { it.isNotEmpty() }?.let {
                put("duration", it)
            }
            put("mode", "video_popup")

            if (AppVisibilityTracker.isForeground) {
                put("message", "Opened '$title' in the video player.")
                put(
                    "note",
                    "The video plays in an in-app popup with rewind/forward 10 seconds and " +
                            "play/pause. Tell the user the popup is open; do not describe " +
                            "frames you cannot see.",
                )
            } else {
                // The popup is drawn by the chat screen, which is not running.
                put(
                    "message",
                    "Opened the video player for '$title'. Bring Naira to the foreground to " +
                            "watch it.",
                )
                put(
                    "note",
                    "The app was in the background, so the popup will appear when the user " +
                            "returns to Naira. Do not claim the video is already visible.",
                )
            }
        }
    }

    /** Starts audio playback for an already-resolved video. */
    private suspend fun startAudio(resolved: ResolvedVideo): JsonObject {
        // Audio and the video popup are mutually exclusive: two decoders playing
        // at once is never what the user asked for.
        VideoPlaybackController.clear()

        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val info = StreamInfo.getInfo(ServiceList.YouTube, resolved.watchUrl)
                bestAudioStream(info)?.let { audio -> info to audio }
            }
        }.getOrElse { throwable ->
            return error(describeFailure(throwable, "prepare that video"))
        } ?: return error(
            "No audio-only stream is exposed for '${resolved.titleHint ?: resolved.watchUrl}'. " +
                    "This usually means a live, premium, or age-restricted video.",
        )

        val (info, audio) = prepared
        val title = cleanTitle(info.name)
        val channel = info.uploaderName?.takeIf { it.isNotBlank() }
        val audioUrl = audio.url?.takeIf { it.isNotBlank() }
            ?: return error("The audio stream URL for '$title' was empty.")

        val started = AppMediaPlayer.play(
            url = audioUrl,
            track = AppMediaPlayer.NowPlaying(
                title = title,
                channel = channel,
                url = info.url ?: resolved.watchUrl,
                videoId = info.id ?: extractYouTubeVideoId(resolved.watchUrl),
            ),
        )

        if (!started) {
            return error(
                "Android could not start playback of '$title'. The stream may be " +
                        "unsupported or the network may be unavailable.",
            )
        }

        return buildJsonObject {
            put("success", true)
            put("action", "play_stream_audio")
            put("message", "Playing '$title'" + (channel?.let { " by $it" } ?: "") + ".")
            put("title", title)
            channel?.let { put("channel", it) }
            put("url", info.url ?: resolved.watchUrl)
            info.id?.let { put("video_id", it) }
            formatDurationText(info.duration).takeIf { it.isNotEmpty() }?.let {
                put("duration", it)
            }
            put("audio_format", audio.format?.name.orEmpty())
            put("mode", "audio_only")
            put(
                "note",
                "Audio is playing through this device's media stream with a playback " +
                        "notification containing rewind/forward 10 seconds, play/pause and " +
                        "stop. Use `multimedia_management` with `control_stream_playback` to stop it programmatically.",
            )
        }
    }

    // ------------------------------------------------------------------
    // control_stream_playback
    // ------------------------------------------------------------------

    fun executeControlAudio(call: FunctionCall): JsonObject {
        val action = jsonStringArg(call, "action")?.trim()?.lowercase()
            ?: return error("Provide an `action`: status or stop.")

        return when (action) {
            "status" -> {
                val playback = AppMediaPlayer.state.value
                val current = AppMediaPlayer.current()
                buildJsonObject {
                    put("success", true)
                    put("action", "status")
                    put("playing", playback.isPlaying)
                    if (current == null) {
                        put("message", "Nothing is playing from this assistant right now.")
                    } else {
                        put("paused", playback.isActive && !playback.isPlaying)
                        current.title?.let { put("title", it) }
                        current.channel?.let { put("channel", it) }
                        current.url?.let { put("url", it) }
                        current.videoId?.let { put("video_id", it) }
                        if (playback.durationMs > 0L) {
                            put(
                                "position",
                                formatDurationText(playback.positionMs / 1000),
                            )
                            put(
                                "duration",
                                formatDurationText(playback.durationMs / 1000),
                            )
                        }
                    }
                }
            }

            "stop" -> {
                val wasPlaying = AppMediaPlayer.state.value.isActive
                AppMediaPlayer.stop()
                buildJsonObject {
                    put("success", true)
                    put("action", "stop")
                    put(
                        "message",
                        if (wasPlaying) "Playback stopped." else "Nothing was playing.",
                    )
                }
            }

            "pause" -> {
                val playback = AppMediaPlayer.state.value
                if (!playback.isActive) {
                    return error("Nothing is playing to pause.")
                }
                AppMediaPlayer.pause()
                buildJsonObject {
                    put("success", true)
                    put("action", "pause")
                    put("message", "Playback paused.")
                }
            }

            "resume" -> {
                val playback = AppMediaPlayer.state.value
                if (!playback.isActive) {
                    return error("Nothing is loaded to resume.")
                }
                AppMediaPlayer.resume()
                buildJsonObject {
                    put("success", true)
                    put("action", "resume")
                    put("message", "Playback resumed.")
                }
            }

            else -> error("`action` must be status, pause, resume, or stop.")
        }
    }

    // ------------------------------------------------------------------
    // Resolution helpers
    // ------------------------------------------------------------------

    /** A video the play tool can hand to the extractor. */
    private data class ResolvedVideo(
        val watchUrl: String,
        val titleHint: String?,
    )

    private fun resolvedFromId(id: String) = ResolvedVideo(
        watchUrl = "https://www.youtube.com/watch?v=$id",
        titleHint = id,
    )

    /** Shared error text when neither `video` nor `query` was supplied. */
    private fun noSourceMessage() =
        "Provide a YouTube `video` URL/id or a `query` to play."

    /**
     * Resolves the `video` / `query` arguments both play tools accept.
     *
     * An explicit URL or id always wins over a search phrase. Returns null when
     * nothing usable was supplied *or* when the value cannot be resolved, so the
     * caller reports one clear failure instead of guessing.
     */
    private suspend fun resolvePlayRequest(call: FunctionCall): ResolvedVideo? {
        val videoArg = jsonStringArg(call, "video")
        val queryArg = jsonStringArg(call, "query")
        return when {
            videoArg != null && !looksLikeYouTubeUrl(videoArg) ->
                extractYouTubeVideoId(videoArg)?.let(::resolvedFromId)

            videoArg != null -> resolveVideo(videoArg)
            queryArg != null -> resolveVideo(queryArg)
            else -> null
        }
    }

    /**
     * Turns [input] into a concrete video.
     *
     * A URL or bare id is used as-is. Anything else is treated as a search phrase
     * and the first video result wins — a deliberate choice: the user said
     * "play <name>" and expects sound, not a list of options.
     */
    private suspend fun resolveVideo(input: String): ResolvedVideo? {
        canonicalWatchUrl(input)?.let { return ResolvedVideo(it, input) }
        return if (looksLikeYouTubeUrl(input)) null else searchFirstVideo(input)
    }

    /** Returns the first video result for [query], or null when there is none. */
    private suspend fun searchFirstVideo(query: String): ResolvedVideo? =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = ServiceList.YouTube
                val queryHandler = service.searchQHFactory.fromQuery(
                    query,
                    listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                    "",
                )
                SearchInfo.getInfo(service, queryHandler)
                    .relatedItems.orEmpty()
                    .filterIsInstance<StreamInfoItem>()
                    .firstNotNullOfOrNull { item -> canonicalWatchUrl(item.url) }
                    ?.let { url -> ResolvedVideo(url, query) }
            }.getOrNull()
        }
}

