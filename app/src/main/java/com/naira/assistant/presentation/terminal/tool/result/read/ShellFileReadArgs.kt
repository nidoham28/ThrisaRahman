package com.naira.assistant.presentation.terminal.tool.result.read

import com.naira.assistant.presentation.terminal.tool.result.args.ShellArgs

/** Parses file_read paging arguments; blank, null and 0 all mean not set. */
internal object ShellFileReadArgs {

    /**
     * Parses file_read paging arguments. Models that fill every schema field (structured output)
     * send null or 0 for parameters they mean to leave out, so blank, null and 0 all mean "not set"
     * for limit, start_line and max_lines. Returns the error message for invalid input.
     */
    fun parse(args: Map<String, kotlinx.serialization.json.JsonElement>): Pair<FileReadArgs?, String?> {
        val offset = ShellArgs.string(args, "offset").toLongOrNull() ?: 0L
        val limit = ShellArgs.string(args, "limit").toLongOrNull() ?: 0L
        val rawStartLine = ShellArgs.string(args, "start_line").takeUnless { it == "0" }.orEmpty()
        val rawMaxLines = ShellArgs.string(args, "max_lines").takeUnless { it == "0" }.orEmpty()
        val startLine = if (rawStartLine.isBlank()) 1 else rawStartLine.toIntOrNull()
            ?: return null to "start_line must be an integer"
        if (startLine < 1) return null to "start_line must be at least 1"
        val maxLines = if (rawMaxLines.isBlank()) FileReadLimits.DEFAULT_LINES else rawMaxLines.toIntOrNull()
            ?: return null to "max_lines must be an integer"
        if (maxLines < 1) return null to "max_lines must be at least 1"
        val lineMode = rawStartLine.isNotBlank() || rawMaxLines.isNotBlank()
        return FileReadArgs(offset, limit, lineMode, startLine, maxLines) to null
    }

}
