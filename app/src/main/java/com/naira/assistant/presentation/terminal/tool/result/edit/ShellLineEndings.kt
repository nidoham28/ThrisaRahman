package com.naira.assistant.presentation.terminal.tool.result.edit

/** Keeps the dominant line ending of a file when an edit inserts new text. */
internal object ShellLineEndings {

    fun preferred(text: String): String? {
        var crlfCount = 0
        var lfCount = 0
        var firstLineEnding: String? = null
        var index = 0
        while (index < text.length) {
            if (text[index] == '\r' && index + 1 < text.length && text[index + 1] == '\n') {
                crlfCount += 1
                if (firstLineEnding == null) firstLineEnding = "\r\n"
                index += 2
            } else {
                if (text[index] == '\n') {
                    lfCount += 1
                    if (firstLineEnding == null) firstLineEnding = "\n"
                }
                index += 1
            }
        }
        return when {
            crlfCount > lfCount -> "\r\n"
            lfCount > crlfCount -> "\n"
            else -> firstLineEnding
        }
    }

    fun String.withEnding(lineEnding: String): String {
        if ('\n' !in this) return this
        val normalized = replace("\r\n", "\n")
        return if (lineEnding == "\n") normalized else normalized.replace("\n", lineEnding)
    }

}
