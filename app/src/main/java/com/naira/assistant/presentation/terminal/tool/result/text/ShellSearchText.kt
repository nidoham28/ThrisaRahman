package com.naira.assistant.presentation.terminal.tool.result.text

import com.naira.assistant.presentation.terminal.tool.result.text.JsonText.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Renders file_glob and file_grep results, with paths shown relative to the search root. */
internal object ShellSearchText {

    fun glob(obj: JsonObject, searchRoot: String?): String {
        val shortener = SearchPathShortener(searchRoot)
        val files = (obj["files"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .map(shortener::shorten)
        return buildString {
            if (shortener.shortened) append("root: ").append(shortener.root).append('\n')
            if (obj.string("truncated") == "true") append("truncated: true\n")
            if (isNotEmpty()) append('\n')
            if (files.isEmpty()) append("(no files)") else files.joinTo(this, "\n")
        }
    }

    fun grep(obj: JsonObject, searchRoot: String?): String {
        val shortener = SearchPathShortener(searchRoot)
        val body = fileGrepBody(obj, shortener)
        return buildString {
            if (shortener.shortened) append("root: ").append(shortener.root).append('\n')
            if (obj.string("truncated") == "true") append("truncated: true\n")
            obj.string("skipped_large_files")?.let { append("skipped_large_files: ").append(it).append('\n') }
            obj.string("warning")?.let { append("warning: ").append(it).append('\n') }
            if (isNotEmpty()) append('\n')
            append(body)
        }
    }

    fun fileGrepBody(obj: JsonObject, shortener: SearchPathShortener): String = buildString {
        val matches = (obj["matches"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (matches.isEmpty()) {
            append("(no matches)")
            return@buildString
        }
        val withContext = matches.any { it["before"] != null || it["after"] != null }
        matches.forEachIndexed { index, match ->
            if (withContext && index > 0) append("--\n")
            val path = shortener.shorten(match.string("path").orEmpty())
            val lineNumber = match.string("line")?.toIntOrNull() ?: 0
            val before = (match["before"] as? JsonArray).orEmpty()
            before.forEachIndexed { i, value ->
                append(path).append('-').append(lineNumber - before.size + i).append('-')
                    .append((value as? JsonPrimitive)?.contentOrNull.orEmpty()).append('\n')
            }
            append(path).append(':').append(lineNumber).append(':').append(match.string("content").orEmpty()).append('\n')
            (match["after"] as? JsonArray).orEmpty().forEachIndexed { i, value ->
                append(path).append('-').append(lineNumber + 1 + i).append('-')
                    .append((value as? JsonPrimitive)?.contentOrNull.orEmpty()).append('\n')
            }
        }
    }.trimEnd('\n')

}
