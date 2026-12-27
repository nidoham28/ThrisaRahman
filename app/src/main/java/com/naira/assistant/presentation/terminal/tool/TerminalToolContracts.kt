package com.naira.assistant.presentation.terminal.tool

const val TERMINAL_MANAGEMENT_TOOL_NAME = "terminal_management"

/** Runtime budget for one terminal tool call; job waits clamp below this so results can return. */
const val TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS = 330_000L

/** Wait budget used when the model omits `timeout_ms` for `shell_exec` or `shell_job_wait`. */
const val TERMINAL_DEFAULT_WAIT_MILLIS = 30_000

/** Where the Linux environment is installed; surfaced by the tool when the sandbox is not ready. */
const val TERMINAL_SETUP_PATH = "Settings → Terminal → Manage Terminal → Install"
