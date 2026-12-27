package com.naira.assistant.presentation.terminal.tool.result.read

/** Paging limits of line-mode file_read. */
internal object FileReadLimits {

    const val DEFAULT_LINES = 200

    const val MAX_LINES = 5_000

    /** Line mode reads at most this many backend slices (16 x 1MB) before giving up on start_line. */
    const val MAX_LINE_SCAN_READS = 16

    /** Line mode cuts single lines at this many chars so one long line cannot stall paging. */
    const val MAX_LINE_CHARS = 16_000

}
