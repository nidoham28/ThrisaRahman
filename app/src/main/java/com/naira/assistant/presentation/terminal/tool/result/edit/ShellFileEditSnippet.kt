package com.naira.assistant.presentation.terminal.tool.result.edit

/**
 * A numbered excerpt of an edited file around one or more changed regions, so the model can
 * confirm an edit without reading the file again. Mirrors Conch's `snippets` (start_line + lines).
 */
data class ShellFileEditSnippet(
    val startLine: Int,
    val lines: List<String>,
)
