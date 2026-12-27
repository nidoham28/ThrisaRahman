package com.naira.assistant.presentation.terminal.tool.result

/** One replacement inside a file_edit batch. */
data class ShellFileEdit(
    val oldString: String,
    val newString: String,
    val replaceAll: Boolean = false,
)
