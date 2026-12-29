package com.naira.assistant.presentation.terminal.tool.result.text

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.args.ShellArgs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Chooses the plain-text form of a terminal tool result; tools without one keep their JSON envelope. */
internal object ShellModelText {

    /**
     * Converts one tool's JSON envelope to the plain text shown to the model.
     *
     * Returns null when [json] is not a JSON object, so the caller keeps the original text.
     * [searchRoot] is the glob/grep `path` argument; result paths under it are shown relative to it.
     */
    fun of(
        toolName: String,
        json: String,
        tailLines: Int? = null,
        searchRoot: String? = null,
        headLines: Int? = null,
    ): String? {
        val obj = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return null
        if (obj["error"] == null) {
            when (toolName) {
                "file_edit", "file_multi_edit" -> return ShellEditResultText.render(obj)
                "file_glob" -> return ShellSearchText.glob(obj, searchRoot)
                "file_grep" -> return ShellSearchText.grep(obj, searchRoot)
            }
        }
        val omit = when {
            toolName != "file_read" -> emptySet()
            obj["start_line"] != null -> FILE_READ_LINE_MODE_OMITTED_KEYS
            else -> FILE_READ_OMITTED_KEYS
        }
        val supportsSelection = toolName in TAIL_LINES_SHELL_TOOLS
        return ShellGenericText.render(obj, tailLines.takeIf { supportsSelection }, omit, headLines.takeIf { supportsSelection })
    }

    /**
     * Renders a tool result for the model: plain text when [toolName] has a plain-text form, otherwise
     * the original JSON envelope.
     */
    fun render(toolName: String, arguments: String, json: String): String {
        if (toolName !in PLAIN_TEXT_SHELL_TOOLS) return json
        val args = ShellArgs.parse(arguments)
        val searchRoot = ShellArgs.string(args, "path").takeIf { toolName == "file_glob" || toolName == "file_grep" }
        val head = headLines(arguments)?.coerceAtMost(ShellLimits.OUTPUT_LINE_SELECTION_MAX)
        val tail = tailLines(arguments)?.coerceAtMost(ShellLimits.OUTPUT_LINE_SELECTION_MAX)
        val text = of(
            toolName = toolName,
            json = json,
            tailLines = tail,
            searchRoot = searchRoot,
            headLines = head,
        ) ?: return json
        val notices = buildList {
            val requestedContext = ShellArgs.string(args, "context").toIntOrNull()
            if (toolName == "file_grep" && requestedContext != null &&
                requestedContext !in 0..ShellLimits.GREP_MAX_CONTEXT_LINES
            ) {
                add("context: ${requestedContext.coerceIn(0, ShellLimits.GREP_MAX_CONTEXT_LINES)} (requested $requestedContext)")
            }
            if (selectorClamped(arguments)) {
                add("line selection capped at ${ShellLimits.OUTPUT_LINE_SELECTION_MAX} lines")
            }
        }
        return if (notices.isEmpty()) text else notices.joinToString("\n", postfix = "\n") + text
    }

    fun tailLines(arguments: String): Int? =
        ShellArgs.string(ShellArgs.parse(arguments), "tail_lines").toIntOrNull()?.takeIf { it > 0 }

    fun headLines(arguments: String): Int? =
        ShellArgs.string(ShellArgs.parse(arguments), "head_lines").toIntOrNull()?.takeIf { it > 0 }

    /** Whether a result selector asks for so many lines that it is clamped before rendering. */
    fun selectorClamped(arguments: String): Boolean {
        val parsed = ShellArgs.parse(arguments)
        return listOf("head_lines", "tail_lines").any { key ->
            val requested = ShellArgs.string(parsed, key).toIntOrNull() ?: return@any false
            requested > ShellLimits.OUTPUT_LINE_SELECTION_MAX
        }
    }

    /**
     * Model-facing plain text for the sandbox shell and file tools. The JSON envelope stays the
     * structured result the UI and state logic read; the model gets `key: value` header lines and
     * then, after one blank line, the raw body (command output or file content) with no JSON escaping.
     */
    val PLAIN_TEXT_SHELL_TOOLS = setOf(
        "shell_exec",
        "shell_job_get",
        "shell_job_wait",
        "shell_job_stop",
        "file_read",
        "file_write",
        "file_edit",
        "file_multi_edit",
        "file_glob",
        "file_grep",
    )

    /** Tools whose output body honours `tail_lines`. */
    val TAIL_LINES_SHELL_TOOLS = setOf("shell_exec", "shell_job_get", "shell_job_wait")

    /** file_read paging fields the model does not need: limit echoes the request, has_more = truncated. */
    val FILE_READ_OMITTED_KEYS = setOf("limit", "returned_bytes", "has_more")

    /** Line mode pages by line number, so byte offsets and the line count (end - start + 1) are noise. */
    val FILE_READ_LINE_MODE_OMITTED_KEYS = FILE_READ_OMITTED_KEYS + setOf("offset", "next_offset", "lines")

}
