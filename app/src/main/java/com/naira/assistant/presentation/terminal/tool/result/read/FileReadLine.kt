package com.naira.assistant.presentation.terminal.tool.result.read


/** One line returned by line-mode file_read, without its terminator. */
internal data class FileReadLine(
    val number: Int,
    val text: String,
    val endOffset: Long,
    /** The line was longer than [FileReadLimits.MAX_LINE_CHARS] and was cut. */
    val clipped: Boolean = false,
)
