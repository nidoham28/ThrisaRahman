package com.naira.assistant.presentation.terminal.tool.result.text

import com.naira.assistant.presentation.terminal.tool.result.text.JsonText.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Renders a file_edit result with its numbered snippets. */
internal object ShellEditResultText {

    fun render(obj: JsonObject): String = buildString {
        append("edited: ").append(obj.string("path").orEmpty()).append('\n')
        obj.string("server")?.let { append("server: ").append(it).append('\n') }
        obj.string("replaced")?.let { append("replaced: ").append(it).append('\n') }
        obj.string("edits")?.let { append("edits: ").append(it).append('\n') }
        obj.string("sha256")?.let { append("sha256: ").append(it).append('\n') }
        val snippets = (obj["snippets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (obj.string("snippets_truncated") == "true") append("snippets_truncated: true\n")
        if (snippets.isEmpty()) return@buildString
        append('\n')
        snippets.forEachIndexed { index, snippet ->
            if (index > 0) append("...\n")
            val start = (snippet["start_line"] as? JsonPrimitive)?.intOrNull ?: 1
            (snippet["lines"] as? JsonArray).orEmpty().forEachIndexed { offset, value ->
                append(String.format(java.util.Locale.ROOT, "%6d\t", start + offset))
                append((value as? JsonPrimitive)?.contentOrNull.orEmpty())
                append('\n')
            }
        }
    }.trimEnd('\n')

}
