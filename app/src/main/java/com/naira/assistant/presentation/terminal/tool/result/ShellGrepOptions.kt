package com.naira.assistant.presentation.terminal.tool.result

data class ShellGrepOptions(
    val caseInsensitive: Boolean = false,
    /** Lines of context on each side of a match, already clamped to 0..10. */
    val context: Int = 0,
)
