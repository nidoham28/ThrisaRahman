package com.naira.assistant.presentation.terminal.tool

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Suppress("EnumEntryName")
@Serializable
enum class TerminalAction {
    // Shell and durable jobs (Agora "shell_*" tools).
    @SerialName("shell_list") shell_list,
    @SerialName("shell_exec") shell_exec,
    @SerialName("shell_job_list") shell_job_list,
    @SerialName("shell_job_get") shell_job_get,
    @SerialName("shell_job_wait") shell_job_wait,
    @SerialName("shell_job_stop") shell_job_stop,

    // Files inside the sandbox (Agora "file_*" tools).
    @SerialName("file_read") file_read,
    @SerialName("file_write") file_write,
    @SerialName("file_edit") file_edit,
    @SerialName("file_multi_edit") file_multi_edit,
    @SerialName("file_glob") file_glob,
    @SerialName("file_grep") file_grep,
    ;

    companion object {
        /** Parses one terminal tool name, or null when [name] is not a terminal tool. */
        fun fromWireName(name: String): TerminalAction? =
            entries.firstOrNull { it.wireName == name }
    }
}

/** The tool name exactly as the model sends and receives it. */
val TerminalAction.wireName: String
    get() = when (this) {
        TerminalAction.shell_list -> "shell_list"
        TerminalAction.shell_exec -> "shell_exec"
        TerminalAction.shell_job_list -> "shell_job_list"
        TerminalAction.shell_job_get -> "shell_job_get"
        TerminalAction.shell_job_wait -> "shell_job_wait"
        TerminalAction.shell_job_stop -> "shell_job_stop"
        TerminalAction.file_read -> "file_read"
        TerminalAction.file_write -> "file_write"
        TerminalAction.file_edit -> "file_edit"
        TerminalAction.file_multi_edit -> "file_multi_edit"
        TerminalAction.file_glob -> "file_glob"
        TerminalAction.file_grep -> "file_grep"
    }

/**
 * Tools that run commands or change sandbox files. Each needs the user's on-screen approval
 * before it runs; the remaining tools only read.
 *
 * This is the single source of truth for the chat agent's approval prompt and for callers that
 * cannot ask the user, so the two can never disagree about what is gated.
 */
val TerminalAction.needsUserApproval: Boolean
    get() = when (this) {
        TerminalAction.shell_exec,
        TerminalAction.file_write,
        TerminalAction.file_edit,
        TerminalAction.file_multi_edit,
        TerminalAction.shell_job_stop -> true

        TerminalAction.shell_list,
        TerminalAction.shell_job_list,
        TerminalAction.shell_job_get,
        TerminalAction.shell_job_wait,
        TerminalAction.file_read,
        TerminalAction.file_glob,
        TerminalAction.file_grep -> false
    }
