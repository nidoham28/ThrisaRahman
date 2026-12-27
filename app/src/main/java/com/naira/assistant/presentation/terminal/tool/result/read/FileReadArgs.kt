package com.naira.assistant.presentation.terminal.tool.result.read

/** Parsed file_read paging arguments; [lineMode] is set only by a non-default start_line/max_lines. */
internal data class FileReadArgs(
    val offset: Long,
    val limit: Long,
    val lineMode: Boolean,
    val startLine: Int,
    val maxLines: Int,
)
