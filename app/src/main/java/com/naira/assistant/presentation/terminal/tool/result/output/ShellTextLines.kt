package com.naira.assistant.presentation.terminal.tool.result.output

import com.naira.assistant.presentation.terminal.tool.result.ShellGrepMatch
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits

/** Line counting, capping and regex search over sandbox file text. */
internal object ShellTextLines {

    /** One line per '\n' plus a final unterminated line; a trailing newline adds no empty line. */
    fun count(content: String): Int =
        content.count { it == '\n' } + if (content.isEmpty() || content.endsWith('\n')) 0 else 1

    /** Caps a returned grep line without splitting a surrogate pair. */
    fun String.shellGrepLine(): String {
        if (length <= ShellLimits.FILE_GREP_MAX_CONTENT_CHARS) return this
        var cut = ShellLimits.FILE_GREP_MAX_CONTENT_CHARS
        if (this[cut - 1].isHighSurrogate()) cut -= 1
        return substring(0, cut)
    }

    /**
     * Appends matches from one file's text until [matches] reaches [limit]. Lines split on LF with a
     * trailing CR stripped and no phantom line after a final newline, matching Conch line numbers.
     */
    fun grep(
        path: String,
        text: String,
        regex: Regex,
        context: Int,
        limit: Int,
        matches: MutableList<ShellGrepMatch>,
    ) {
        val lines = text.split('\n').toMutableList()
        if (lines.isNotEmpty() && lines.last().isEmpty()) lines.removeAt(lines.lastIndex)
        for (i in lines.indices) lines[i] = lines[i].removeSuffix("\r")
        for ((index, line) in lines.withIndex()) {
            if (!regex.containsMatchIn(line)) continue
            matches += ShellGrepMatch(
                path = path,
                line = index + 1,
                content = line.shellGrepLine(),
                before = if (context > 0) {
                    lines.subList(maxOf(0, index - context), index).map { it.shellGrepLine() }
                } else emptyList(),
                after = if (context > 0) {
                    lines.subList(index + 1, minOf(lines.size, index + 1 + context)).map { it.shellGrepLine() }
                } else emptyList(),
            )
            if (matches.size >= limit) return
        }
    }

}
