package com.naira.assistant.presentation.terminal.tool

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
 */
internal object TerminalModelText {
    fun render(action: String, argumentsJson: String, envelope: String): String {
        val failed = runCatching { Json.parseToJsonElement(envelope).jsonObject.containsKey("error") }
            .getOrDefault(false)
        return if (failed) envelope else ShellModelText.render(action, argumentsJson, envelope)
    }
}
