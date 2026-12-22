package com.nidoham.terminal

/**
 * Plain-text result of one accepted terminal command.
 *
 * [toPlainText] turns raw terminal output into a concise, model-readable string:
 * ANSI escapes and carriage-return progress updates are removed, the tail of long
 * output is kept, and failures report their exit code.
 */
data class TerminalCommandResult(
    val command: String,
    val exitCode: Int,
    val output: String = "",
    val error: String? = null,
) {
    val success: Boolean get() = error == null && exitCode == 0

    fun toPlainText(limit: Int = MAX_OUTPUT_CHARS): String {
        error?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
        val cleaned = TerminalOutputSanitizer.clean(output)
        if (cleaned.isEmpty()) {
            return if (success) {
                "Command finished without output."
            } else {
                "Command failed with exit code $exitCode."
            }
        }
        val body = if (cleaned.length > limit) {
            "… (earlier output trimmed)\n" + cleaned.takeLast(limit)
        } else {
            cleaned
        }
        return if (success) body else "$body\n(exit code $exitCode)"
    }

    companion object {
        const val MAX_OUTPUT_CHARS = 6_000
    }
}

/** Stable interface for running accepted terminal commands and receiving plain output. */
interface TerminalCommandInterface {
    fun execute(command: String, callback: (TerminalCommandResult) -> Unit)
}

internal object TerminalOutputSanitizer {
    private val escapeSequences = Regex("\u001B(?:\\[[0-?]*[ -/]*[@-~]|\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)|[@-Z\\\\-_])")

    fun clean(raw: String): String {
        if (raw.isEmpty()) return ""
        val withoutEscapes = escapeSequences.replace(raw, "")
        return withoutEscapes
            .replace("\r\n", "\n")
            .split('\n')
            .joinToString("\n") { line ->
                val visible = line.substringAfterLast('\r')
                visible.filter { character -> character == '\t' || character >= ' ' }
            }
            .trim()
    }
}
