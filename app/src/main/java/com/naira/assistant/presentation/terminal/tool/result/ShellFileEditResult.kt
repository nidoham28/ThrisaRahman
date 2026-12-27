package com.naira.assistant.presentation.terminal.tool.result

import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEditSnippet

data class ShellFileEditResult(
    val replacements: Int,
    val sha256: String = "",
    val error: String? = null,
    /** Excerpts of the edited file; empty when the backend does not produce snippets. */
    val snippets: List<ShellFileEditSnippet> = emptyList(),
    val snippetsTruncated: Boolean = false,
)
