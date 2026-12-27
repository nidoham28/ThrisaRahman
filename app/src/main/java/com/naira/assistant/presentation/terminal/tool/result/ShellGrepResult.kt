package com.naira.assistant.presentation.terminal.tool.result


data class ShellGrepResult(
    val matches: List<ShellGrepMatch>,
    val truncated: Boolean,
    /** Candidate files skipped for exceeding the 500 KB grep cap. */
    val skippedLargeFiles: Int = 0,
    /** False when the backend silently ignored a context request (older Conch servers). */
    val contextSupported: Boolean = true,
)
