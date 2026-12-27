package com.naira.assistant.presentation.terminal.tool.result.json

import com.naira.assistant.presentation.terminal.tool.result.ShellGrepResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The file_grep envelope, kept parseable by dropping whole matches instead of letting the stored result be clipped. */
internal object ShellGrepJson {

    /**
     * file_grep tool JSON; context arrays are omitted when empty.
     *
     * The result is stored and shown as JSON, and the generation pipeline clips stored results at
     * [maxLength]. A clipped envelope no longer parses, so the card and the detail sheet lose the match
     * list. Whole matches are dropped from the end instead, and `truncated` is set, so the JSON always
     * stays complete and within [maxLength].
     */
    fun envelope(
        pattern: String,
        grep: ShellGrepResult,
        contextRequested: Boolean,
        maxLength: Int = ShellLimits.RESULT_LENGTH_LIMIT,
    ): String {
        val matches = grep.matches.map { m ->
            buildJsonObject {
                put("path", m.path); put("line", m.line); put("content", m.content)
                if (m.before.isNotEmpty()) {
                    putJsonArray("before") { m.before.forEach { add(JsonPrimitive(it)) } }
                }
                if (m.after.isNotEmpty()) {
                    putJsonArray("after") { m.after.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }
        fun envelope(kept: List<JsonObject>, truncated: Boolean): String = buildJsonObject {
            put("type", "file_grep"); put("pattern", pattern)
            put("matches", JsonArray(kept))
            put("truncated", truncated)
            if (grep.skippedLargeFiles > 0) put("skipped_large_files", grep.skippedLargeFiles)
            if (contextRequested && !grep.contextSupported) {
                put("context_supported", false)
                put("warning", "this Conch server ignores context; upgrade Conch for context lines")
            }
        }.toString()

        val full = envelope(matches, grep.truncated)
        if (full.length <= maxLength) return full
        // Fixed part measured exactly as emitted below (truncated=true, no matches).
        var remaining = maxLength - envelope(emptyList(), truncated = true).length
        var keep = 0
        for (match in matches) {
            val cost = match.toString().length + if (keep > 0) 1 else 0
            if (cost > remaining) break
            remaining -= cost
            keep++
        }
        return envelope(matches.subList(0, keep), truncated = true)
    }

}
