package com.naira.assistant.presentation.terminal.tool

/** Says why the sandbox cannot run a command and what the user does about it. */
internal object TerminalSetupGuidance {
    const val NOT_INSTALLED_DETAIL = "Sandbox rootfs not installed"
    const val UNSUPPORTED_DEVICE =
        "This device cannot run it: its Linux binaries need an arm64-v8a device."

    fun message(detail: String?): String {
        val reason = detail?.trim().orEmpty()
        return when {
            reason.contains("arm64-v8a", ignoreCase = true) -> UNSUPPORTED_DEVICE
            reason.isEmpty() || reason == NOT_INSTALLED_DETAIL ->
                "The Linux environment is not installed yet, so no command can run. To set it up: " +
                    "$TERMINAL_SETUP_PATH (Alpine is the smallest download), then confirm with shell_list."
            else ->
                "The Linux environment is not ready ($reason). Open $TERMINAL_SETUP_PATH, reset the " +
                    "environment and install it again, then confirm with shell_list."
        }
    }
}
