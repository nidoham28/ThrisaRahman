package com.naira.assistant.presentation.terminal.tool.result

data class ShellFileReadResult(
    val content: String,
    val lines: Int,
    val totalLines: Int,
    val totalBytes: Long,
    val returnedBytes: Long,
    val offset: Long,
    val limit: Long,
    val truncated: Boolean,
    val error: String? = null,
    /**
     * Raw file bytes consumed from [offset], including split UTF-8 bytes trimmed from either end.
     * Paging continues at offset + bytesRead. -1 means unknown; callers then fall back to the
     * UTF-8 length of [content], which is exact for valid UTF-8.
     */
    val bytesRead: Long = -1L,
    /** SHA-256 of the whole file for expected_sha256; empty when the backend did not compute it. */
    val sha256: String = "",
)
