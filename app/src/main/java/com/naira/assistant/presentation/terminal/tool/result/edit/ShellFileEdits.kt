package com.naira.assistant.presentation.terminal.tool.result.edit

import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import com.naira.assistant.presentation.terminal.tool.result.edit.ShellLineEndings.withEnding

/** Applies file_edit batches to text: matching, line-ending-aware replacement and the SHA-256 guard. */
internal object ShellFileEdits {

    fun apply(
        content: String,
        oldString: String,
        newString: String,
        replaceAll: Boolean,
    ): Pair<String?, ShellFileEditResult> =
        apply(content, listOf(ShellFileEdit(oldString, newString, replaceAll)))

    /**
     * Applies [edits] in order, each seeing the previous result. Any failure returns a null content so
     * callers write nothing. A single edit keeps the legacy error wording; batches prefix the index.
     */
    fun apply(
        content: String,
        edits: List<ShellFileEdit>,
    ): Pair<String?, ShellFileEditResult> {
        val batched = edits.size > 1
        var current = content
        var total = 0
        val tracker = FileEditRangeTracker()
        for ((index, edit) in edits.withIndex()) {
            val prefix = if (batched) "edits[$index]: " else ""
            val suffix = if (batched) "; no changes written" else ""
            if (edit.oldString.isEmpty()) {
                return null to ShellFileEditResult(0, error = "${prefix}old_string is required")
            }
            val matches = matchRanges(current, edit.oldString)
            if (matches.isEmpty()) {
                val detail = if (batched && index > 0) " after applying earlier edits" else ""
                return null to ShellFileEditResult(0, error = "${prefix}old_string not found in file$detail$suffix")
            }
            if (matches.size > 1 && !edit.replaceAll) {
                return null to ShellFileEditResult(
                    0,
                    error = "${prefix}found ${matches.size} matches of old_string; " +
                        "set replace_all=true or provide a unique match$suffix",
                )
            }
            val selectedMatches = if (edit.replaceAll) matches else matches.take(1)
            val inserted = mutableListOf<IntArray>()
            current = replaceMatches(current, selectedMatches, edit.newString, inserted)
            tracker.apply(selectedMatches, inserted)
            total += selectedMatches.size
        }
        val (snippets, snippetsTruncated) = tracker.snippets(current)
        return current to ShellFileEditResult(
            replacements = total,
            snippets = snippets,
            snippetsTruncated = snippetsTruncated,
        )
    }

    fun matchRanges(content: String, oldString: String): List<IntRange> {
        require(oldString.isNotEmpty())

        val normalizedContent = StringBuilder(content.length)
        val originalBoundaries = IntArray(content.length + 1)
        var originalIndex = 0
        var normalizedLength = 0
        originalBoundaries[0] = 0
        while (originalIndex < content.length) {
            if (
                content[originalIndex] == '\r' &&
                originalIndex + 1 < content.length &&
                content[originalIndex + 1] == '\n'
            ) {
                normalizedContent.append('\n')
                originalIndex += 2
            } else {
                normalizedContent.append(content[originalIndex])
                originalIndex += 1
            }
            normalizedLength += 1
            originalBoundaries[normalizedLength] = originalIndex
        }

        val normalizedText = normalizedContent.toString()
        val normalizedOldString = oldString.replace("\r\n", "\n")
        val matches = mutableListOf<IntRange>()
        var searchIndex = 0
        while (searchIndex <= normalizedText.length - normalizedOldString.length) {
            val normalizedStart = normalizedText.indexOf(normalizedOldString, searchIndex)
            if (normalizedStart < 0) break
            val normalizedEnd = normalizedStart + normalizedOldString.length
            matches += originalBoundaries[normalizedStart] until originalBoundaries[normalizedEnd]
            searchIndex = normalizedEnd
        }
        return matches
    }

    /**
     * Replaces [matches] with [newString]. When [inserted] is given, it receives the half-open
     * [start, end) range of each replacement in the returned content, in match order.
     */
    fun replaceMatches(
        content: String,
        matches: List<IntRange>,
        newString: String,
        inserted: MutableList<IntArray>? = null,
    ): String {
        if (matches.isEmpty()) return content

        val fileLineEnding = ShellLineEndings.preferred(content)
        return buildString {
            var sourceIndex = 0
            matches.forEach { match ->
                require(match.first >= sourceIndex && match.last < content.length)
                append(content, sourceIndex, match.first)
                val matchedText = content.substring(match)
                val lineEnding = ShellLineEndings.preferred(matchedText)
                    ?: fileLineEnding
                    ?: ShellLineEndings.preferred(newString)
                    ?: "\n"
                val insertedStart = length
                append(newString.withEnding(lineEnding))
                inserted?.add(intArrayOf(insertedStart, length))
                sourceIndex = match.last + 1
            }
            append(content, sourceIndex, content.length)
        }
    }

    fun sha256(content: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(content)
            .joinToString("") { "%02x".format(it) }

    /**
     * Optimistic-concurrency guard shared by the SSH and sandbox backends, matching Conch's wording.
     * [current] is null when the file does not exist.
     */
    fun expectedSha256Error(expected: String, current: ByteArray?): String? {
        if (expected.isBlank()) return null
        if (current == null) return "verify expected_sha256: file does not exist"
        val actual = sha256(current)
        return if (actual.equals(expected.trim(), ignoreCase = true)) null
        else "file changed concurrently: expected sha256 ${expected.trim()}, got $actual"
    }

}
