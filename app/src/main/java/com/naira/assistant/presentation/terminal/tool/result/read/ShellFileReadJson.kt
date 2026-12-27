package com.naira.assistant.presentation.terminal.tool.result.read

import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Bounded file_read envelopes: byte mode, line mode and the normalized not-found error. */
internal object ShellFileReadJson {

    fun content(
        server: String,
        path: String,
        result: ShellFileReadResult,
        maxLength: Int = ShellLimits.RESULT_LENGTH_LIMIT,
    ): String {
        require(maxLength > 0)
        // Bytes the backend consumed for the full slice. Older Conch servers do not report it; the UTF-8
        // length of the content is exact for valid UTF-8 there.
        val fullConsumed = if (result.bytesRead >= 0) {
            result.bytesRead
        } else {
            result.content.toByteArray(Charsets.UTF_8).size.toLong()
        }
        fun encode(content: String, truncated: Boolean, trimmed: Boolean): String = buildJsonObject {
            put("type", "file_read")
            put("server", server)
            put("path", path)
            put("content", content)
            put("lines", ShellTextLines.count(content))
            put("total_lines", result.totalLines)
            put("total_bytes", result.totalBytes)
            val contentBytes = content.toByteArray(Charsets.UTF_8).size
            put("returned_bytes", contentBytes)
            put("offset", result.offset)
            put("limit", result.limit)
            if (result.sha256.isNotEmpty()) put("sha256", result.sha256)
            put("truncated", truncated)
            if (truncated) {
                // A JSON-trimmed slice ends on a character boundary, so its UTF-8 length is the safe
                // continuation point; an untrimmed one continues after every byte the backend consumed.
                put("next_offset", result.offset + if (trimmed) contentBytes.toLong() else fullConsumed)
            }
        }.toString()
        val fullResult = encode(result.content, result.truncated, trimmed = false)
        if (fullResult.length <= maxLength) return fullResult
        var low = 0
        var high = result.content.length
        var best = encode("", truncated = true, trimmed = true)
        while (low <= high) {
            val midpoint = low + (high - low) / 2
            val safeLength = if (
                midpoint in 1 until result.content.length &&
                result.content[midpoint - 1].isHighSurrogate() &&
                result.content[midpoint].isLowSurrogate()
            ) {
                midpoint - 1
            } else {
                midpoint
            }
            val candidate = encode(result.content.substring(0, safeLength), truncated = true, trimmed = true)
            if (candidate.length <= maxLength) {
                best = candidate
                low = midpoint + 1
            } else {
                high = midpoint - 1
            }
        }
        return best
    }

    /** Runs a line-mode file_read through [read] and returns the bounded tool JSON or an error. */
    suspend fun lines(
        server: String,
        path: String,
        offset: Long,
        startLine: Int,
        maxLines: Int,
        read: suspend (offset: Long, limit: Long) -> ShellFileReadResult,
    ): String {
        var readError: String? = null
        val lines = try {
            FileReadLineCollector.collect(
                offset = offset,
                startLine = startLine,
                maxLines = maxLines.coerceIn(1, FileReadLimits.MAX_LINES),
                read = read,
                onError = { readError = it },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return error(server, path, e.message ?: "Read failed")
        } ?: return error(server, path, readError ?: "Read failed")
        return encodeLines(server, path, offset.coerceAtLeast(0), startLine, lines)
    }

    fun encodeLines(
        server: String,
        path: String,
        offset: Long,
        startLine: Int,
        result: FileReadLines,
        maxLength: Int = ShellLimits.RESULT_LENGTH_LIMIT,
    ): String {
        require(maxLength > 0)
        fun encode(count: Int): String = buildJsonObject {
            val lines = result.lines.subList(0, count)
            val width = (lines.lastOrNull()?.number ?: startLine).toString().length.coerceAtLeast(6)
            put("type", "file_read")
            put("server", server)
            put("path", path)
            put(
                "content",
                lines.joinToString("\n") { line -> line.number.toString().padStart(width) + "\t" + line.text },
            )
            put("start_line", startLine)
            put("end_line", lines.lastOrNull()?.number ?: (startLine - 1))
            put("lines", count)
            put("total_lines", result.totalLines)
            put("total_bytes", result.totalBytes)
            if (result.sha256.isNotEmpty()) put("sha256", result.sha256)
            put("offset", offset)
            val hasMore = result.hasMore || count < result.lines.size
            put("has_more", hasMore)
            put("truncated", hasMore)
            if (hasMore) {
                val last = lines.lastOrNull()
                put("next_start_line", (last?.number ?: (startLine - 1)) + 1)
                when {
                    last != null -> put("next_offset", last.endOffset)
                    result.scanStoppedAt >= 0 -> put("next_offset", result.scanStoppedAt)
                }
            }
            if (lines.any { it.clipped }) put("long_lines_clipped_at_chars", FileReadLimits.MAX_LINE_CHARS)
            if (result.notReached) {
                put(
                    "message",
                    if (result.scanStoppedAt >= 0) {
                        "start_line $startLine was not reached within the first 16MB scanned from offset $offset; " +
                            "continue with offset=${result.scanStoppedAt} (line numbers then restart at 1)"
                    } else {
                        "start_line $startLine is past the end of the file"
                    },
                )
            }
        }.toString()
        val full = encode(result.lines.size)
        if (full.length <= maxLength) return full
        // Drop trailing lines until the envelope fits; always a whole number of lines.
        var low = 0
        var high = result.lines.size - 1
        var best = encode(0)
        while (low <= high) {
            val mid = low + (high - low) / 2
            val candidate = encode(mid)
            if (candidate.length <= maxLength) {
                best = candidate
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return best
    }

    /** Normalize only explicit failed reads. The backend diagnostic remains available for inspection. */
    fun error(server: String, path: String, diagnostic: String): String {
        val reason = diagnostic.trim()
        val missingReasons = setOf(
            "The system cannot find the file specified.",
            "The system cannot find the path specified.",
            "no such file or directory",
            "file does not exist",
        )
        val missing = reason.equals("File not found: $path", ignoreCase = true) ||
            listOf("open", "stat", "lstat").any { operation ->
                listOf("$operation $path: ", "$operation: $operation $path: ").any { prefix ->
                    reason.startsWith(prefix) && reason.removePrefix(prefix).let { suffix ->
                        missingReasons.any { it.equals(suffix, ignoreCase = true) }
                    }
                }
            } || listOf(
                "$path (No such file or directory)",
                "$path (The system cannot find the file specified)",
            ).any { reason.equals(it, ignoreCase = true) }
        val message = if (missing) "File not found: $path" else diagnostic
        return buildJsonObject {
            put("type", "file_read")
            put("error", "error")
            put("message", message)
            put("server", server)
            put("path", path)
            if (missing && diagnostic != message) put("detail", diagnostic)
        }.toString()
    }

}
