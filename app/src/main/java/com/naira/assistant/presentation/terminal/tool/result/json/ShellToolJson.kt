package com.naira.assistant.presentation.terminal.tool.result.json

import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** JSON envelopes for failed and successful terminal tool calls, as the UI and the model receive them. */
internal object ShellToolJson {

    fun error(type: String, message: String, server: String? = null, command: String? = null): String {
        return buildJsonObject {
            if (type.isNotBlank()) put("type", type)
            put("error", "error"); put("message", message)
            if (server != null) put("server", server)
            if (command != null) put("command", command)
        }.toString()
    }

    /** Successful file_edit / file_multi_edit JSON; both share type "file_edit" for one detail view. */
    fun editSuccess(server: String, path: String, result: ShellFileEditResult, editCount: Int): String =
        buildJsonObject {
            put("type", "file_edit")
            put("server", server)
            put("path", path)
            put("replaced", result.replacements)
            if (editCount > 1) put("edits", editCount)
            if (result.sha256.isNotBlank()) put("sha256", result.sha256)
            if (result.snippets.isNotEmpty()) {
                putJsonArray("snippets") {
                    result.snippets.forEach { snippet ->
                        add(buildJsonObject {
                            put("start_line", snippet.startLine)
                            putJsonArray("lines") { snippet.lines.forEach { add(JsonPrimitive(it)) } }
                        })
                    }
                }
            }
            if (result.snippetsTruncated) put("snippets_truncated", true)
        }.toString()

    /**
     * Error for a patch call that omits new_string. When the call also carries content, the model
     * most likely confused the two parameter sets, so the message points content at the modes that
     * do use it; [contentUses] names them, for example "replace".
     */
    fun missingNewString(withContent: Boolean, contentUses: String): String {
        val misuse = if (withContent) "; content is only used by $contentUses" else ""
        return "Error: patch requires new_string$misuse. " +
            "Retry with new_string set; an explicit empty string deletes the matched text."
    }

}
