package com.naira.assistant.presentation.terminal.tool.result.text

import com.naira.assistant.presentation.terminal.tool.result.text.JsonText.oneLine
import com.naira.assistant.presentation.terminal.tool.result.text.JsonText.scalar
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Renders a tool envelope as key: value header lines followed by the raw body. */
internal object ShellGenericText {

    fun render(obj: JsonObject, tailLines: Int?, omit: Set<String> = emptySet(), headLines: Int? = null): String {
        val fields = LinkedHashMap<String, JsonElement>()
        fun collect(source: JsonObject) {
            for ((key, value) in source) {
                if (key == "result" && value is JsonObject) {
                    collect(value)
                    continue
                }
                if (key !in fields) fields[key] = value
            }
        }
        collect(obj)

        val header = StringBuilder()
        fun line(key: String, value: String) {
            header.append(key).append(": ").append(value).append('\n')
        }

        // A generic `error: error` code only adds noise in front of the message.
        val errorCode = fields.remove("error")?.scalar()
        val message = fields.remove("message")?.scalar()
        when {
            errorCode != null && errorCode != "error" -> {
                line("error", errorCode)
                message?.let { line("message", it.oneLine()) }
            }
            errorCode != null -> line("error", (message ?: "error").oneLine())
            message != null -> line("message", message.oneLine())
        }

        val bodyKey = BODY_KEYS.firstOrNull { (fields[it] as? JsonPrimitive)?.isString == true }
        var body = bodyKey?.let { (fields.remove(it) as JsonPrimitive).content }
        BODY_KEYS.forEach { fields.remove(it) }

        for ((key, value) in fields) {
            if (key in OMITTED_KEYS || key in omit) continue
            val rendered = when {
                value is JsonNull -> null
                value is JsonPrimitive && value.isString -> value.content.takeIf(String::isNotEmpty)?.oneLine()
                value is JsonPrimitive && value.content == "false" -> null
                value is JsonPrimitive -> value.content
                value is JsonArray && value.isEmpty() -> null
                else -> value.toString()
            } ?: continue
            line(key, rendered)
        }

        if (!body.isNullOrEmpty() && (headLines != null || tailLines != null)) {
            val lines = body.removeSuffix("\n").split('\n')
            val head = (headLines ?: 0).coerceIn(0, lines.size)
            val tail = (tailLines ?: 0).coerceIn(0, lines.size)
            val remaining = (lines.size - head - tail).coerceAtLeast(0)
            if (remaining > 0) {
                if (headLines != null) line("output_head_lines", "first $head of ${lines.size}")
                if (tailLines != null) line("output_tail_lines", "last $tail of ${lines.size}")
                line("output_omitted_lines", remaining.toString())
            }
            // An overlapping head/tail keeps the full output once; never duplicate lines.
            body = if (head + tail <= lines.size) {
                buildList {
                    addAll(lines.take(head))
                    if (remaining > 0) add("... ($remaining lines omitted) ...")
                    addAll(lines.takeLast(tail))
                }.joinToString("\n")
            } else {
                lines.joinToString("\n")
            }
        }
        return when {
            body == null -> header.toString().trimEnd().ifEmpty { "ok" }
            body.isEmpty() -> header.append("\n(no ${bodyKey ?: "output"})").toString().trimStart('\n')
            else -> header.append('\n').append(body).toString().trimStart('\n')
        }
    }

    /** Envelope fields that repeat the call arguments or only matter to the UI. */
    val OMITTED_KEYS = setOf(
        "type", "command", "durable", "created_at", "started_at", "finished_at", "output_bytes", "workdir",
    )

    val BODY_KEYS = listOf("output", "content", "result_raw")

}
