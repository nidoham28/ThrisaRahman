package com.naira.assistant.core.tools.executor

import android.content.Context
import com.naira.assistant.core.sandbox.SHELL_COMMAND_MAX_BYTES
import com.naira.assistant.core.sandbox.SHELL_FILE_GREP_MAX_CONTEXT_LINES
import com.naira.assistant.core.sandbox.SHELL_FILE_WRITE_MAX_BYTES
import com.naira.assistant.core.sandbox.SHELL_WORKDIR_MAX_BYTES
import com.naira.assistant.core.sandbox.SandboxManager
import com.naira.assistant.core.sandbox.SandboxRuntime
import com.naira.assistant.core.sandbox.ShellFileEdit
import com.naira.assistant.core.sandbox.ShellGrepOptions
import com.naira.assistant.core.sandbox.boundedFileReadJson
import com.naira.assistant.core.sandbox.fileEditSuccessJson
import com.naira.assistant.core.sandbox.fileGrepJson
import com.naira.assistant.core.sandbox.fileReadErrorJson
import com.naira.assistant.core.sandbox.jsonError
import com.naira.assistant.core.sandbox.lineModeFileReadJson
import com.naira.assistant.core.sandbox.parseFileEditArgs
import com.naira.assistant.core.sandbox.parseFileMultiEditArgs
import com.naira.assistant.core.sandbox.parseFileReadArgs
import com.naira.assistant.core.sandbox.readableFileToolFailure
import com.naira.assistant.core.sandbox.shellFileSha256
import com.naira.assistant.core.sandbox.shellModelText
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.builtin.TerminalAction
import com.naira.assistant.tool.builtin.TerminalManagementArgs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Routes `terminal_management` actions into the on-device PRoot sandbox (ported from Agora's
 * Local Sandbox shell/file tools).
 *
 * Each action returns Agora's JSON envelope; the model receives the plain-text rendering from
 * [shellModelText], while the JSON envelope stays structured for the chat UI.
 */
object TerminalToolExecutor {
    private const val SERVER_NAME = "Local Sandbox"
    private const val BACKGROUND_JOB_MAX_MS = 7_200_000
    private const val MIN_WAIT_JOB_MS = 1_000
    private const val FOREGROUND_WAIT_MAX_MS = 295_000
    private const val CALL_TIMEOUT_MS = 320_000L
    private const val INITIAL_WAIT_POLL_MS = 500L
    private const val MAX_WAIT_POLL_MS = 5_000L

    private val TERMINAL_JOB_STATES = setOf(
        "succeeded",
        "failed",
        "timed_out",
        "stopped",
        "interrupted",
    )

    /**
     * Runs one terminal action and returns both forms of the result:
     * - [TerminalOutcome.envelope] is the structured JSON the UI parses;
     * - [TerminalOutcome.modelText] is the plain-text view the model receives.
     */
    suspend fun execute(call: FunctionCall, context: Context): TerminalOutcome {
        val args = try {
            json.decodeFromJsonElement(TerminalManagementArgs.serializer(), call.args)
        } catch (error: Exception) {
            val message = jsonError("terminal_management", "Invalid arguments: ${error.message}")
            return TerminalOutcome(envelope = message, modelText = message)
        }
        val argumentsJson = call.args.toString()
        val envelope = try {
            withTimeout(CALL_TIMEOUT_MS) {
                dispatch(args, call.args, context.applicationContext)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            jsonError(args.action.actionName, error.message ?: "Terminal action failed")
        }
        return TerminalOutcome(
            envelope = envelope,
            modelText = shellModelText(args.action.actionName, argumentsJson, envelope),
        )
    }

    data class TerminalOutcome(
        val envelope: String,
        val modelText: String,
    )

    /** The model-facing action name; matches the plain-text formatter keys. */
    private val TerminalAction.actionName: String
        get() = when (this) {
            TerminalAction.shell_list -> "shell_list"
            TerminalAction.shell_exec -> "shell_exec"
            TerminalAction.shell_job_list -> "shell_job_list"
            TerminalAction.shell_job_get -> "shell_job_get"
            TerminalAction.shell_job_wait -> "shell_job_wait"
            TerminalAction.shell_job_stop -> "shell_job_stop"
            TerminalAction.file_read -> "file_read"
            TerminalAction.file_write -> "file_write"
            TerminalAction.file_edit -> "file_edit"
            TerminalAction.file_multi_edit -> "file_multi_edit"
            TerminalAction.file_glob -> "file_glob"
            TerminalAction.file_grep -> "file_grep"
        }

    private suspend fun dispatch(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        context: Context,
    ): String = when (args.action) {
        TerminalAction.shell_list -> shellList(context)
        TerminalAction.shell_exec -> shellExec(args, context)
        TerminalAction.shell_job_list -> withManager("shell_job_list", context) { manager ->
            manager.listJobs((args.offset ?: 0).coerceAtLeast(0), (args.limit ?: 10).coerceIn(1, 100))
        }
        TerminalAction.shell_job_get -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) jsonError("shell_job_get", "job_id is required")
            else withManager("shell_job_get", context) { manager -> manager.getJob(jobId) }
        }
        TerminalAction.shell_job_wait -> shellJobWait(args, context)
        TerminalAction.shell_job_stop -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) jsonError("shell_job_stop", "job_id is required")
            else withManager("shell_job_stop", context) { manager -> manager.stopJob(jobId) }
        }
        TerminalAction.file_read -> fileRead(args, rawArgs, context)
        TerminalAction.file_write -> fileWrite(args, context)
        TerminalAction.file_edit -> fileEdit(args, rawArgs, context, multi = false)
        TerminalAction.file_multi_edit -> fileEdit(args, rawArgs, context, multi = true)
        TerminalAction.file_glob -> fileGlob(args, context)
        TerminalAction.file_grep -> fileGrep(args, context)
    }

    private fun managerOrNull(context: Context): SandboxManager? =
        runCatching { SandboxRuntime.manager(context) }.getOrNull()

    /**
     * Runs [block] against the installed sandbox, converting unavailability and exceptions into
     * the tool's JSON error envelope.
     */
    private suspend fun withManager(
        action: String,
        context: Context,
        block: suspend (SandboxManager) -> String,
    ): String {
        val manager = managerOrNull(context)
            ?: return jsonError(action, "Local Terminal is unavailable on this device.")
        if (!manager.isAvailable()) {
            val detail = manager.lastError?.takeIf(String::isNotBlank)
                ?: "Install a Linux environment in Settings → Terminal first."
            return jsonError(action, "Local Terminal is not installed: $detail")
        }
        return try {
            block(manager)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            jsonError(action, error.message ?: "Terminal action failed")
        }
    }

    // ── shell_list ────────────────────────────────────────────

    private fun shellList(context: Context): String {
        val manager = managerOrNull(context)
        val available = manager?.isAvailableSync() == true
        val description = manager?.distribution?.value
            ?.let { "${it.displayName} ${it.versionLabel} on-device" }
            ?: "Linux on-device"
        return buildJsonObject {
            put("type", "shell_list")
            put(
                "devices",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("name", SERVER_NAME)
                            put("description", description)
                            put("type", "local")
                            put("installed", available)
                        },
                    )
                },
            )
        }.toString()
    }

    // ── shell_exec / jobs ─────────────────────────────────────

    private suspend fun shellExec(args: TerminalManagementArgs, context: Context): String {
        val command = args.command.orEmpty()
        if (command.isBlank()) return jsonError("shell_exec", "command is required")
        if (command.toByteArray(Charsets.UTF_8).size > SHELL_COMMAND_MAX_BYTES) {
            return jsonError("shell_exec", "command exceeds 64KB limit")
        }
        val workdir = args.workdir.orEmpty()
        if (workdir.toByteArray(Charsets.UTF_8).size > SHELL_WORKDIR_MAX_BYTES) {
            return jsonError("shell_exec", "workdir exceeds 32KB limit")
        }
        val rawTimeout = args.timeout_ms
            ?: return jsonError("shell_exec", "timeout_ms is required", command = command)
        val background = args.background == true
        val timeoutMax = if (background) BACKGROUND_JOB_MAX_MS else FOREGROUND_WAIT_MAX_MS
        val timeoutMs = rawTimeout.coerceIn(MIN_WAIT_JOB_MS, timeoutMax)
        val description = args.description.orEmpty()

        return withManager("shell_exec", context) { manager ->
            if (background) {
                manager.startJob(command, workdir, timeoutMs, description)
            } else {
                executeForegroundJob(manager, command, workdir, timeoutMs, description)
            }
        }
    }

    /**
     * Starts the command as a durable job, then treats foreground execution as a bounded wait on
     * that same process: expiry returns ownership through `job_id` and never kills or replays it.
     */
    private suspend fun executeForegroundJob(
        manager: SandboxManager,
        command: String,
        workdir: String,
        waitMs: Int,
        description: String,
    ): String {
        val startRaw = manager.startJob(command, workdir, BACKGROUND_JOB_MAX_MS, description)
        val start = runCatching { Json.parseToJsonElement(startRaw).jsonObject }.getOrNull()
            ?: return startRaw
        if (start["error"] != null) return startRaw
        val jobId = (start["job_id"] as? JsonPrimitive)?.content
            ?.takeIf(String::isNotBlank)
            ?: return jsonError("shell_exec", "Sandbox started a job without returning job_id", command = command)

        val startMs = System.currentTimeMillis()
        var pollMs = INITIAL_WAIT_POLL_MS
        while (true) {
            currentCoroutineContext().ensureActive()
            val raw = runCatching { manager.getJob(jobId) }.getOrNull()
            if (raw != null && isTerminalJobPayload(raw)) {
                val result = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
                return buildJsonObject {
                    put("type", "shell_exec")
                    put("server", SERVER_NAME)
                    put("command", command)
                    put("job_id", jobId)
                    put("durable", true)
                    if (result != null) put("result", result) else put("result_raw", raw)
                }.toString()
            }
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed >= waitMs) {
                return buildJsonObject {
                    put("type", "shell_exec")
                    put("server", SERVER_NAME)
                    put("command", command)
                    put("job_id", jobId)
                    put("background", true)
                    put("state", "running")
                    put("waited_ms", elapsed)
                    put(
                        "note",
                        "Foreground wait expired; the same durable job is still running. " +
                            "Use shell_job_wait to await it. The command was not killed or restarted.",
                    )
                }.toString()
            }
            val remaining = (waitMs - elapsed).toLong().coerceAtLeast(1L)
            delay(minOf(pollMs, remaining))
            pollMs = (pollMs * 2).coerceAtMost(MAX_WAIT_POLL_MS)
        }
    }

    private suspend fun shellJobWait(args: TerminalManagementArgs, context: Context): String {
        val jobId = args.job_id?.takeIf(String::isNotBlank)
            ?: return jsonError("shell_job_wait", "job_id is required")
        val rawTimeout = args.timeout_ms
            ?: return jsonError("shell_job_wait", "timeout_ms is required")
        val timeoutMs = rawTimeout.coerceIn(MIN_WAIT_JOB_MS, FOREGROUND_WAIT_MAX_MS)
        return withManager("shell_job_wait", context) { manager ->
            val startMs = System.currentTimeMillis()
            var pollMs = INITIAL_WAIT_POLL_MS
            var latestSnapshot: String? = null
            while (true) {
                currentCoroutineContext().ensureActive()
                val raw = runCatching { manager.getJob(jobId) }.getOrNull()
                if (raw != null) {
                    latestSnapshot = raw
                    if (isTerminalJobPayload(raw)) {
                        val result = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
                        return@withManager buildJsonObject {
                            put("type", "shell_job_wait")
                            put("job_id", jobId)
                            put("waited_ms", System.currentTimeMillis() - startMs)
                            if (result != null) put("result", result) else put("result_raw", raw)
                        }.toString()
                    }
                }
                val elapsed = System.currentTimeMillis() - startMs
                if (elapsed >= timeoutMs) {
                    val snapshot = latestSnapshot
                        ?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
                    return@withManager buildJsonObject {
                        put("type", "shell_job_wait")
                        put("job_id", jobId)
                        put("state", "running")
                        put("waited_ms", elapsed)
                        put("timed_out", true)
                        snapshot?.get("output")?.let { put("output", it) }
                        snapshot?.get("output_bytes")?.let { put("output_bytes", it) }
                        snapshot?.get("truncated")?.let { put("truncated", it) }
                        put(
                            "note",
                            "Job still running. Call shell_job_wait again to keep waiting, or " +
                                "shell_job_get for a one-shot look.",
                        )
                    }.toString()
                }
                delay(minOf(pollMs, (timeoutMs - elapsed).toLong().coerceAtLeast(1L)))
                pollMs = (pollMs * 2).coerceAtMost(MAX_WAIT_POLL_MS)
            }
            @Suppress("UNREACHABLE_CODE")
            ""
        }
    }

    private fun isTerminalJobPayload(raw: String): Boolean {
        if (raw.isBlank()) return false
        val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return false
        val state = (obj["state"] as? JsonPrimitive)?.content?.lowercase()
        if (state != null) return state in TERMINAL_JOB_STATES
        return obj["error"] != null
    }

    // ── files ─────────────────────────────────────────────────

    private suspend fun fileRead(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        context: Context,
    ): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError("file_read", "path is required")
        val (readArgs, argError) = parseFileReadArgs(rawArgs)
        if (readArgs == null) return jsonError("file_read", argError ?: "Invalid arguments")
        return withManager("file_read", context) { manager ->
            try {
                if (readArgs.lineMode) {
                    lineModeFileReadJson(
                        SERVER_NAME,
                        path,
                        readArgs.offset,
                        readArgs.startLine,
                        readArgs.maxLines,
                    ) { at, size -> manager.fileRead(path, at, size) }
                } else {
                    val result = manager.fileRead(path, readArgs.offset, readArgs.limit)
                    if (result.error != null) fileReadErrorJson(SERVER_NAME, path, result.error)
                    else boundedFileReadJson(server = SERVER_NAME, path = path, result = result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                fileReadErrorJson(SERVER_NAME, path, error.message ?: "Read failed")
            }
        }
    }

    private suspend fun fileWrite(args: TerminalManagementArgs, context: Context): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError("file_write", "path is required")
        val content = args.content
            ?: return jsonError("file_write", "content is required")
        if (content.toByteArray(Charsets.UTF_8).size > SHELL_FILE_WRITE_MAX_BYTES) {
            return jsonError("file_write", "content exceeds 1MB limit")
        }
        return withManager("file_write", context) { manager ->
            val error = manager.fileWrite(path, content, args.expected_sha256?.trim().orEmpty())
            if (error != null) {
                jsonError("file_write", error)
            } else {
                buildJsonObject {
                    put("type", "file_write")
                    put("path", path)
                    put("ok", true)
                    put("sha256", shellFileSha256(content.toByteArray(Charsets.UTF_8)))
                }.toString()
            }
        }
    }

    private suspend fun fileEdit(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        context: Context,
        multi: Boolean,
    ): String {
        val toolName = if (multi) "file_multi_edit" else "file_edit"
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError(toolName, "path is required")
        val parsed = if (multi) parseFileMultiEditArgs(rawArgs) else parseFileEditArgs(rawArgs)
        val edits: List<ShellFileEdit> = parsed.getOrElse { error ->
            return jsonError(toolName, error.message ?: "invalid edit arguments")
        }
        return withManager(toolName, context) { manager ->
            val result = manager.fileEdit(path, edits, args.expected_sha256?.trim().orEmpty())
            result.error?.let { return@withManager jsonError(toolName, it, server = SERVER_NAME) }
            fileEditSuccessJson(SERVER_NAME, path, result, edits.size)
        }
    }

    private suspend fun fileGlob(args: TerminalManagementArgs, context: Context): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return jsonError("file_glob", "pattern is required")
        return withManager("file_glob", context) { manager ->
            try {
                val (files, truncated) = manager.fileGlob(pattern, args.path.orEmpty(), args.depth)
                buildJsonObject {
                    put("type", "file_glob")
                    put("pattern", pattern)
                    put("files", buildJsonArray { files.forEach { add(JsonPrimitive(it)) } })
                    put("truncated", truncated)
                }.toString()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                jsonError(
                    "file_glob",
                    readableFileToolFailure("file_glob", error.message),
                    server = SERVER_NAME,
                )
            }
        }
    }

    private suspend fun fileGrep(args: TerminalManagementArgs, context: Context): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return jsonError("file_grep", "pattern is required")
        val contextLines = (args.context ?: 0).coerceIn(0, SHELL_FILE_GREP_MAX_CONTEXT_LINES)
        val options = ShellGrepOptions(
            caseInsensitive = args.case_insensitive == true,
            context = contextLines,
        )
        return withManager("file_grep", context) { manager ->
            try {
                manager.fileGrep(pattern, args.path.orEmpty(), args.glob.orEmpty(), options).fold(
                    onSuccess = { grep -> fileGrepJson(pattern, grep, contextRequested = contextLines > 0) },
                    onFailure = { error ->
                        jsonError(
                            "file_grep",
                            readableFileToolFailure("file_grep", error.message),
                            server = SERVER_NAME,
                        )
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                jsonError(
                    "file_grep",
                    readableFileToolFailure("file_grep", error.message),
                    server = SERVER_NAME,
                )
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
}
