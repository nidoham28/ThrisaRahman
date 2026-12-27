package com.naira.assistant.presentation.terminal.tool.result.read

import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits

/** Collects numbered lines for line-mode file_read by paging through the backend reader. */
internal object FileReadLineCollector {

    /**
     * Collects [maxLines] lines from [startLine] (1-based, counted from [offset]) by paging through
     * [read]. Lines split on LF; a trailing CR is stripped from the returned text but counted in
     * [FileReadLine.endOffset]. A backend error is passed to [onError] and the result is null.
     */
    suspend fun collect(
        offset: Long,
        startLine: Int,
        maxLines: Int,
        maxContentBytes: Int = ShellLimits.FILE_READ_MAX_BYTES.toInt(),
        read: suspend (offset: Long, limit: Long) -> ShellFileReadResult,
        onError: (String) -> Unit,
    ): FileReadLines? {
        require(startLine >= 1 && maxLines >= 1)
        val collected = mutableListOf<FileReadLine>()
        var position = offset.coerceAtLeast(0)
        var lineNumber = 1
        // Bytes of the current (unterminated) line consumed so far, and its text when it is in range.
        var pendingBytes = 0L
        val pending = StringBuilder()
        var contentBytes = 0
        var totalLines = 0
        var totalBytes = 0L
        var sha256 = ""
        var first = true

        fun inRange() = lineNumber >= startLine
        fun finishLine(lineEnd: Long) {
            if (inRange()) {
                var text = pending.toString().removeSuffix("\r")
                val clipped = text.length > FileReadLimits.MAX_LINE_CHARS
                if (clipped) {
                    var cut = FileReadLimits.MAX_LINE_CHARS
                    if (text[cut - 1].isHighSurrogate()) cut -= 1
                    text = text.substring(0, cut)
                }
                collected += FileReadLine(lineNumber, text, lineEnd, clipped)
                contentBytes += text.toByteArray(Charsets.UTF_8).size + 1
            }
            pending.setLength(0)
            pendingBytes = 0
            lineNumber += 1
        }
        fun full() = collected.size >= maxLines || contentBytes >= maxContentBytes

        repeat(FileReadLimits.MAX_LINE_SCAN_READS) {
            val slice = read(position, ShellLimits.FILE_READ_MAX_BYTES)
            slice.error?.let { onError(it); return null }
            if (first) {
                totalLines = slice.totalLines
                totalBytes = slice.totalBytes
                sha256 = slice.sha256
                first = false
            }
            val consumed = if (slice.bytesRead >= 0) {
                slice.bytesRead
            } else {
                slice.content.toByteArray(Charsets.UTF_8).size.toLong()
            }
            // Byte offset of the character being scanned; leading bytes the backend trimmed (offset
            // inside a rune) are attributed to the first character.
            var cursor = position + (consumed - slice.content.toByteArray(Charsets.UTF_8).size).coerceAtLeast(0)
            val text = slice.content
            var segmentStart = 0
            while (segmentStart <= text.length) {
                val newline = text.indexOf('\n', segmentStart)
                val segmentEnd = if (newline < 0) text.length else newline
                val segment = text.substring(segmentStart, segmentEnd)
                val segmentBytes = segment.toByteArray(Charsets.UTF_8).size
                if (inRange()) {
                    val room = FileReadLimits.MAX_LINE_CHARS + 1 - pending.length
                    if (room > 0) pending.append(segment, 0, minOf(room, segment.length))
                }
                pendingBytes += segmentBytes
                cursor += segmentBytes
                if (newline < 0) break
                cursor += 1
                finishLine(cursor)
                if (full()) {
                    val atEnd = !slice.truncated && newline == text.length - 1
                    return FileReadLines(collected, hasMore = !atEnd, totalLines, totalBytes, sha256 = sha256)
                }
                segmentStart = newline + 1
            }
            position += consumed
            if (!slice.truncated) {
                // End of file: an unterminated final line still counts.
                if (pendingBytes > 0 || pending.isNotEmpty()) finishLine(position)
                return FileReadLines(
                    collected,
                    hasMore = false,
                    totalLines = totalLines,
                    totalBytes = totalBytes,
                    notReached = collected.isEmpty() && startLine > 1,
                    sha256 = sha256,
                )
            }
            if (consumed <= 0) {
                onError("file_read made no progress at byte $position")
                return null
            }
        }
        if (collected.isNotEmpty()) {
            // Budget exhausted mid-range: report what we have and point at the unread remainder.
            return FileReadLines(collected, hasMore = true, totalLines, totalBytes, sha256 = sha256)
        }
        return FileReadLines(
            collected,
            hasMore = true,
            totalLines = totalLines,
            totalBytes = totalBytes,
            notReached = true,
            scanStoppedAt = position,
            sha256 = sha256,
        )
    }

}
