package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.text.ShellModelText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** One terminal action result in both forms: the JSON the UI parses and the text the model reads. */
data class TerminalOutcome(
    val envelope: String,
    val modelText: String,
)

/**
 * The model's view of one envelope. Failures stay as the JSON envelope: the chat UI marks a
 * result that carries an `error` key as failed, and the message is short enough to read as-is.
 *
 * Successful results are bounded at [ShellLimits.MODEL_TEXT_LENGTH_LIMIT]: the structured JSON
 * envelope keeps the full bounded output for UI inspection, while the model receives a readable
 * prefix and an explicit truncation notice instead of a context-blowing payload.
 */
internal object TerminalModelText {
    fun render(action: String, argumentsJson: String, envelope: String): String {
        val failed = runCatching { Json.parseToJsonElement(envelope).jsonObject.containsKey("error") }
            .getOrDefault(false)
        val text = if (failed) envelope else ShellModelText.render(action, argumentsJson, envelope)
        return truncateForModel(text)
    }

    /** Cuts the model-facing text on a UTF-8 character boundary and says how much was omitted. */
    fun truncateForModel(text: String, maxChars: Int = ShellLimits.MODEL_TEXT_LENGTH_LIMIT): String {
        if (text.length <= maxChars) return text
        val notice = "\n\n[terminal output truncated to $maxChars characters; " +
            "the full structured result remains in the tool card. Narrow the command with " +
            "head_lines/tail_lines, redirect to a file, or use file_read line mode.]"
        val budget = (maxChars - notice.length).coerceAtLeast(1)
        var cut = budget
        if (cut > 0 && cut < text.length && text[cut - 1].isHighSurrogate() && text[cut].isLowSurrogate()) {
            cut -= 1
        }
        return text.substring(0, cut) + notice
    }
}
