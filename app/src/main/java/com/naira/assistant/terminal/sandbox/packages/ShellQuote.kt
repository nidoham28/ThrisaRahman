package com.naira.assistant.terminal.sandbox.packages

/** Quotes one argument for the guest shell, the way a shell script would. */
internal object ShellQuote {
    fun wrap(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
