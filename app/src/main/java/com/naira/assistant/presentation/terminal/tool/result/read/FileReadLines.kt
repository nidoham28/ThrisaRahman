package com.naira.assistant.presentation.terminal.tool.result.read


internal data class FileReadLines(
    val lines: List<FileReadLine>,
    /** True when the file continues past the last returned line. */
    val hasMore: Boolean,
    val totalLines: Int,
    val totalBytes: Long,
    /** Set when start_line was not reached within the scan budget or the file ended first. */
    val notReached: Boolean = false,
    /** Byte offset where scanning stopped when [notReached] because of the scan budget. */
    val scanStoppedAt: Long = -1L,
    /** Whole-file sha256 from the first backend slice; empty when the backend omits it. */
    val sha256: String = "",
)
