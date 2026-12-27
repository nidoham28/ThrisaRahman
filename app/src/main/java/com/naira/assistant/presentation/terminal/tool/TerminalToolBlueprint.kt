package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription

fun terminalManagementToolBlueprint(): ToolBlueprint = toolBlueprint<TerminalManagementArgs>(
    name = TERMINAL_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Runs Linux shell commands and manages durable jobs and files inside Naira's on-device sandbox, " +
            "with bounded paged output.",
        trigger = "Use when the user asks to run a terminal or Linux command, install or inspect a package, " +
            "list/read/edit/search files for programming or diagnostics, or manage a long-running sandbox command.",
        notFor = "Do not use for ordinary notes, calendar, reminders, or phone UI actions, and never for Android root " +
            "or system changes. Do not re-run a command that was started as a durable job; inspect it with shell_job_get " +
            "or shell_job_wait instead. Never claim work succeeded unless the result shows it.",
        prerequisite = "Start with `action=shell_list` when unsure: it reports whether the Linux environment is " +
            "installed. If it is not, or a result says the terminal is not installed, tell the user to install it at " +
            "$TERMINAL_SETUP_PATH and stop; retrying other actions cannot work before that. Valid actions: " +
            "shell_list, shell_exec, shell_job_list, shell_job_get, shell_job_wait, shell_job_stop, file_read, " +
            "file_write, file_edit, file_multi_edit, file_glob, file_grep. Sandbox paths are absolute guest paths " +
            "such as /home/naira. Its `access` field says what is reachable: `sandbox` keeps every action inside " +
            "the sandbox, and `full` also mounts the device's shared storage at the reported `shared_storage` path.",
    ),
    timeoutMillis = TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS,
    approval = { args -> args.action.needsUserApproval },
)
