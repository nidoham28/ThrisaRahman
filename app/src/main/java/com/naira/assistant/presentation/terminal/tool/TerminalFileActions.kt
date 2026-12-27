package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.args.ShellEditArgs
import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEdits
import com.naira.assistant.presentation.terminal.tool.result.json.ShellGrepJson
import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolFailure
import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolJson
import com.naira.assistant.presentation.terminal.tool.result.read.ShellFileReadArgs
import com.naira.assistant.presentation.terminal.tool.result.read.ShellFileReadJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The sandbox file actions of `terminal_management`: read, write, edit, glob and grep. */
internal object TerminalFileActions {

    suspend fun read(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        managerProvider: () -> SandboxManager?,
    ): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("file_read", "path is required")
        val (readArgs, argError) = ShellFileReadArgs.parse(rawArgs)
        if (readArgs == null) return ShellToolJson.error("file_read", argError ?: "Invalid arguments")
        return withManager("file_read", managerProvider) { manager ->
            try {
                if (readArgs.lineMode) {
                    ShellFileReadJson.lines(
                        TerminalCallBudget.SERVER_NAME,
                        path,
                        readArgs.offset,
                        readArgs.startLine,
                        readArgs.maxLines,
                    ) { at, size -> manager.fileRead(path, at, size) }
                } else {
                    val result = manager.fileRead(path, readArgs.offset, readArgs.limit)
                    if (result.error != null) ShellFileReadJson.error(TerminalCallBudget.SERVER_NAME, path, result.error)
                    else ShellFileReadJson.content(server = TerminalCallBudget.SERVER_NAME, path = path, result = result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ShellFileReadJson.error(TerminalCallBudget.SERVER_NAME, path, error.message ?: "Read failed")
            }
        }
    }

    suspend fun write(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("file_write", "path is required")
        val content = args.content
            ?: return ShellToolJson.error("file_write", "content is required")
        if (content.toByteArray(Charsets.UTF_8).size > ShellLimits.FILE_WRITE_MAX_BYTES) {
            return ShellToolJson.error("file_write", "content exceeds 1MB limit")
        }
        return withManager("file_write", managerProvider) { manager ->
            val error = manager.fileWrite(path, content, args.expected_sha256?.trim().orEmpty())
            if (error != null) {
                ShellToolJson.error("file_write", error)
            } else {
                buildJsonObject {
                    put("type", "file_write")
                    put("path", path)
                    put("ok", true)
                    put("sha256", ShellFileEdits.sha256(content.toByteArray(Charsets.UTF_8)))
                }.toString()
            }
        }
    }

    suspend fun edit(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        managerProvider: () -> SandboxManager?,
        multi: Boolean,
    ): String {
        val toolName = if (multi) "file_multi_edit" else "file_edit"
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error(toolName, "path is required")
        val parsed = if (multi) ShellEditArgs.batch(rawArgs) else ShellEditArgs.single(rawArgs)
        val edits: List<ShellFileEdit> = parsed.getOrElse { error ->
            return ShellToolJson.error(toolName, error.message ?: "invalid edit arguments")
        }
        return withManager(toolName, managerProvider) { manager ->
            val result = manager.fileEdit(path, edits, args.expected_sha256?.trim().orEmpty())
            result.error?.let { return@withManager ShellToolJson.error(toolName, it, server = TerminalCallBudget.SERVER_NAME) }
            ShellToolJson.editSuccess(TerminalCallBudget.SERVER_NAME, path, result, edits.size)
        }
    }

    suspend fun glob(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("file_glob", "pattern is required")
        return withManager("file_glob", managerProvider) { manager ->
            try {
                val (files, truncated) = manager.fileGlob(pattern, args.path.orEmpty(), args.depth)
                buildJsonObject {
                    put("type", "file_glob")
                    put("pattern", pattern)
                    put("files", buildJsonArray { files.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                    put("truncated", truncated)
                }.toString()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ShellToolJson.error(
                    "file_glob",
                    ShellToolFailure.readable("file_glob", error.message),
                    server = TerminalCallBudget.SERVER_NAME,
                )
            }
        }
    }

    suspend fun grep(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("file_grep", "pattern is required")
        val contextLines = (args.context ?: 0).coerceIn(0, ShellLimits.GREP_MAX_CONTEXT_LINES)
        val options = ShellGrepOptions(
            caseInsensitive = args.case_insensitive == true,
            context = contextLines,
        )
        return withManager("file_grep", managerProvider) { manager ->
            try {
                manager.fileGrep(pattern, args.path.orEmpty(), args.glob.orEmpty(), options).fold(
                    onSuccess = { grep -> ShellGrepJson.envelope(pattern, grep, contextRequested = contextLines > 0) },
                    onFailure = { error ->
                        ShellToolJson.error(
                            "file_grep",
                            ShellToolFailure.readable("file_grep", error.message),
                            server = TerminalCallBudget.SERVER_NAME,
                        )
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ShellToolJson.error(
                    "file_grep",
                    ShellToolFailure.readable("file_grep", error.message),
                    server = TerminalCallBudget.SERVER_NAME,
                )
            }
        }
    }

    /**
     * Runs [block] against the installed sandbox, converting unavailability and exceptions into
     * the tool's JSON error envelope.
     */
    private suspend fun withManager(
        action: String,
        managerProvider: () -> SandboxManager?,
        block: suspend (SandboxManager) -> String,
    ): String = TerminalSession.withManager(action, managerProvider, block)
}
