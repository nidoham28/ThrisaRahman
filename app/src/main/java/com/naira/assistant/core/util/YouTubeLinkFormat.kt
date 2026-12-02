package com.naira.assistant.core.util

/**
 * Pure helpers that turn whatever the model passes for a YouTube video into the
 * canonical forms NewPipeExtractor and the tools need.
 *
 * They are plain string logic (no Android, no network) so the rules that decide
 * which video a request refers to can be unit-tested without a device. Getting
 * this wrong plays the wrong video, which is worse than failing.
 */

/** Length of a YouTube video ID (`dQw4w9WgXcQ`). */
private const val VIDEO_ID_LENGTH = 11

/** Canonical watch URL used for extraction and for the user-facing result. */
private const val WATCH_URL_PREFIX = "https://www.youtube.com/watch?v="

/**
 * A video ID is exactly [VIDEO_ID_LENGTH] characters; anything shorter or longer
 * is not an ID and must not be forwarded to the extractor.
 */
private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{$VIDEO_ID_LENGTH}$")

/**
 * Returns the 11-character video ID in [input], or null when [input] is neither
 * a video ID nor a YouTube URL that contains one.
 *
 * Accepts the shapes users and models actually produce:
 *  - a bare ID: `dQw4w9WgXcQ`
 *  - `https://www.youtube.com/watch?v=dQw4w9WgXcQ` (extra query params allowed)
 *  - `https://youtu.be/dQw4w9WgXcQ`
 *  - `https://m.youtube.com/watch?v=...`, `https://music.youtube.com/watch?v=...`
 *  - `https://www.youtube.com/shorts/dQw4w9WgXcQ`
 *  - `https://www.youtube.com/live/dQw4w9WgXcQ`
 *  - `https://www.youtube.com/embed/dQw4w9WgXcQ`
 */
internal fun extractYouTubeVideoId(input: String?): String? {
    val value = input?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (VIDEO_ID_REGEX.matches(value)) return value

    // `youtu.be/<id>` carries the ID in the path; `/shorts/`, `/live/` and
    // `/embed/` do the same. `v=` wins everywhere it appears.
    val fromQuery = value.substringAfter("v=", missingDelimiterValue = "")
        .substringBefore('&')
        .substringBefore('#')
        .takeIf { VIDEO_ID_REGEX.matches(it) }
    if (fromQuery != null) return fromQuery

    for (marker in listOf("youtu.be/", "/shorts/", "/live/", "/embed/")) {
        val index = value.indexOf(marker)
        if (index < 0) continue
        val candidate = value.substring(index + marker.length)
            .substringBefore('?')
            .substringBefore('&')
            .substringBefore('#')
            .substringBefore('/')
        if (VIDEO_ID_REGEX.matches(candidate)) return candidate
    }
    return null
}

/**
 * Canonical watch URL for [input], or null when no video ID can be recovered.
 *
 * Extraction needs a URL, so callers must not pass a raw search phrase here —
 * a phrase must go through the search tool first.
 */
internal fun canonicalWatchUrl(input: String?): String? =
    extractYouTubeVideoId(input)?.let { WATCH_URL_PREFIX + it }

/**
 * True when [input] already looks like a URL rather than a search phrase.
 *
 * Used to decide whether "play X" means "open this exact video" or "search for
 * X and play the first result".
 */
internal fun looksLikeYouTubeUrl(input: String?): Boolean {
    val value = input?.trim()?.lowercase() ?: return false
    if (value.isEmpty()) return false
    return value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("youtu.be/") ||
            value.startsWith("www.youtube.com/") ||
            value.startsWith("youtube.com/") ||
            value.startsWith("m.youtube.com/")
}

/**
 * Formats a duration in seconds as `m:ss` or `h:mm:ss`.
 *
 * Unknown or non-positive durations render as an empty string so callers omit
 * the field instead of printing `0:00`, which reads as a real length.
 */
internal fun formatDurationText(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return ""
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * Formats a millisecond position/duration as `m:ss` or `h:mm:ss`.
 *
 * Unlike [formatDurationText] this always renders something, because the video
 * popup and the playback notification print a live clock where a blank label
 * would look broken. Sub-second values render as `0:00`.
 */
internal fun formatDurationMs(durationMs: Long): String =
    formatDurationText((durationMs / 1000L).coerceAtLeast(0L)).ifEmpty { "0:00" }
