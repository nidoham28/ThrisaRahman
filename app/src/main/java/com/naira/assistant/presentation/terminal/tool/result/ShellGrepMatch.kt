package com.naira.assistant.presentation.terminal.tool.result

/** One regex match inside a sandbox file, with optional surrounding context lines. */
data class ShellGrepMatch(
    val path: String,
    val line: Int,
    val content: String,
    val before: List<String> = emptyList(),
    val after: List<String> = emptyList(),
)
