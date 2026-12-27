package com.naira.assistant.core.tools.executor

import android.content.Context
import com.naira.assistant.core.sandbox.SHARED_STORAGE_REMEDY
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
import com.naira.assistant.tool.builtin.TERMINAL_DEFAULT_WAIT_MILLIS
import com.naira.assistant.tool.builtin.TERMINAL_SETUP_PATH
import com.naira.assistant.tool.builtin.wireName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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

    private const val NOT_INSTALLED_DETAIL = "Sandbox rootfs not installed"
    private const val UNSUPPORTED_DEVICE =
        "This device cannot run it: its Linux binaries need an arm64-v8a device."

    private val TERMINAL_JOB_STATES = setOf(
        "succeeded",
        "failed",
        "timed_out",
        "stopped",
        "interrupted",
    )

    /** Runs one terminal action against the process-shared sandbox. */
    suspend fun execute(call: FunctionCall, context: Context): TerminalOutcome =
        executeWith(call) { managerOrNull(context.applicationContext) }

    /**
     * Runs one terminal action and returns both forms of the result:
     * - [TerminalOutcome.envelope] is the structured JSON the UI parses;
     * - [TerminalOutcome.modelText] is the plain-text view the model receives.
     *
     * [managerProvider] yields the installed sandbox or null where none can exist; tests inject a
     * fake manager here instead of the Android-backed one.
     */
    internal suspend fun executeWith(
        call: FunctionCall,
        managerProvider: () -> SandboxManager?,
    ): TerminalOutcome {
        val args = try {
            json.decodeFromJsonElement(TerminalManagementArgs.serializer(), call.args)
        } catch (error: Exception) {
            val message = jsonError("terminal_management", "Invalid arguments: ${error.message}")
            return TerminalOutcome(envelope = message, modelText = message)
        }
        val argumentsJson = call.args.toString()
        val action = args.action.wireName
        val envelope = try {
            terminalCallTimeout(CALL_TIMEOUT_MS, action) {
                dispatch(args, call.args, managerProvider)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            jsonError(action, error.message ?: "Terminal action failed")
        }
        return TerminalOutcome(
            envelope = envelope,
            modelText = modelText(action, argumentsJson, envelope),
        )
    }

    /**
     * Runs [block] under the tool's call budget. A budget that runs out is an execution failure
     * the model can act on, not a cancellation of its caller: the exception a timeout raises is a
     * CancellationException, and letting it escape silently ends the whole agent turn instead of
     * returning a result.
     */
    internal suspend fun terminalCallTimeout(
        timeoutMs: Long,
        action: String,
        block: suspend () -> String,
    ): String = try {
        withTimeout(timeoutMs) { block() }
    } catch (timedOut: TimeoutCancellationException) {
        // If the enclosing coroutine is the one being cancelled, the timeout is incidental.
        if (!currentCoroutineContext().isActive) throw timedOut
        jsonError(
            action,
            "Timed out after ${timeoutMs / 1_000} seconds. A background job may still be " +
                "holding the terminal: stop it with shell_job_stop, or narrow the request, then retry.",
        )
    }

    data class TerminalOutcome(
        val envelope: String,
        val modelText: String,
    )

    /**
     * The model's view of one envelope. Failures stay as the JSON envelope: the chat UI marks a
     * result that carries an `error` key as failed, and the message is short enough to read as-is.
     */
    private fun modelText(action: String, argumentsJson: String, envelope: String): String {
        val failed = runCatching { Json.parseToJsonElement(envelope).jsonObject.containsKey("error") }
            .getOrDefault(false)
        return if (failed) envelope else shellModelText(action, argumentsJson, envelope)
    }

    private suspend fun dispatch(
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        managerProvider: () -> SandboxManager?,
    ): String = when (args.action) {
        TerminalAction.shell_list -> shellList(managerProvider)
        TerminalAction.shell_exec -> shellExec(args, managerProvider)
        TerminalAction.shell_job_list -> withManager("shell_job_list", managerProvider) { manager ->
            manager.listJobs((args.offset ?: 0).coerceAtLeast(0), (args.limit ?: 10).coerceIn(1, 100))
        }
        TerminalAction.shell_job_get -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) jsonError("shell_job_get", "job_id is required")
            else withManager("shell_job_get", managerProvider) { manager -> manager.getJob(jobId) }
        }
        TerminalAction.shell_job_wait -> shellJobWait(args, managerProvider)
        TerminalAction.shell_job_stop -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) jsonError("shell_job_stop", "job_id is required")
            else withManager("shell_job_stop", managerProvider) { manager -> manager.stopJob(jobId) }
        }
        TerminalAction.file_read -> fileRead(args, rawArgs, managerProvider)
        TerminalAction.file_write -> fileWrite(args, managerProvider)
        TerminalAction.file_edit -> fileEdit(args, rawArgs, managerProvider, multi = false)
        TerminalAction.file_multi_edit -> fileEdit(args, rawArgs, managerProvider, multi = true)
        TerminalAction.file_glob -> fileGlob(args, managerProvider)
        TerminalAction.file_grep -> fileGrep(args, managerProvider)
    }

    private fun managerOrNull(context: Context): SandboxManager? =
        runCatching { SandboxRuntime.manager(context) }.getOrNull()

    /** Says why the sandbox cannot run a command and what the user does about it. */
    internal fun unavailableMessage(detail: String?): String {
        val reason = detail?.trim().orEmpty()
        return when {
            reason.contains("arm64-v8a", ignoreCase = true) -> UNSUPPORTED_DEVICE
            reason.isEmpty() || reason == NOT_INSTALLED_DETAIL ->
                "The Linux environment is not installed yet, so no command can run. To set it up: " +
                    "$TERMINAL_SETUP_PATH (Alpine is the smallest download), then confirm with shell_list."
            else ->
                "The Linux environment is not ready ($reason). Open $TERMINAL_SETUP_PATH, reset the " +
                    "environment and install it again, then confirm with shell_list."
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
    ): String {
        val manager = managerProvider()
            ?: return jsonError(action, "The local terminal is unavailable. $UNSUPPORTED_DEVICE")
        if (!manager.isAvailable()) {
            return jsonError(action, unavailableMessage(manager.lastError))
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

    private fun shellList(managerProvider: () -> SandboxManager?): String {
        val manager = managerProvider()
        val available = manager?.isAvailableSync() == true
        val description = manager?.distribution?.value
            ?.let { "${it.displayName} ${it.versionLabel} on-device" }
            ?: "Linux on-device"
        val sharedStorage = manager?.sharedStoragePath()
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
            // Where this terminal can reach. A shell cannot tell an unreachable mount from an empty
            // folder, so the model reads it here instead of guessing.
            put("access", if (sharedStorage == null) "sandbox" else "full")
            if (sharedStorage != null) {
                put("shared_storage", sharedStorage)
            } else if (available) {
                put("note", "Only the sandbox is reachable. $SHARED_STORAGE_REMEDY")
            }
            // The one action that works before setup, so it also tells the model what to do next.
            if (manager == null) {
                put("setup", "No terminal can run on this device. $UNSUPPORTED_DEVICE")
            } else if (!available) {
                put(
                    "setup",
                    "installed is false: no Linux environment is installed, so every other action " +
                        "fails. Tell the user to install one at $TERMINAL_SETUP_PATH " +
                        "(Alpine is the smallest download), then run shell_list again.",
                )
            }
        }.toString()
    }

    // ── shell_exec / jobs ─────────────────────────────────────

    private suspend fun shellExec(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val command = args.command.orEmpty()
        if (command.isBlank()) return jsonError("shell_exec", "command is required")
        if (command.toByteArray(Charsets.UTF_8).size > SHELL_COMMAND_MAX_BYTES) {
            return jsonError("shell_exec", "command exceeds 64KB limit")
        }
        val workdir = args.workdir.orEmpty()
        if (workdir.toByteArray(Charsets.UTF_8).size > SHELL_WORKDIR_MAX_BYTES) {
            return jsonError("shell_exec", "workdir exceeds 32KB limit")
        }
        val background = args.background == true
        val timeoutMax = if (background) BACKGROUND_JOB_MAX_MS else FOREGROUND_WAIT_MAX_MS
        val timeoutMs = (args.timeout_ms ?: TERMINAL_DEFAULT_WAIT_MILLIS).coerceIn(MIN_WAIT_JOB_MS, timeoutMax)
        val description = args.description.orEmpty()

        return withManager("shell_exec", managerProvider) { manager ->
            val envelope = if (background) {
                manager.startJob(command, workdir, timeoutMs, description)
            } else {
                executeForegroundJob(manager, command, workdir, timeoutMs, description)
            }
            withStorageNote(envelope, storageNote(manager, command))
        }
    }

    /** Command text that names the device's storage rather than a sandbox path. */
    private val STORAGE_PATHS = listOf("/mnt/shared", "/sdcard", "/storage/emulated")

    /**
     * A shell cannot tell why /mnt/shared is empty: the mount is decided before PRoot starts.
     * Without this note the model reports an empty folder while the user's files are unreachable,
     * and it wastes a call on /sdcard, which is /mnt/shared inside the sandbox.
     */
    private fun storageNote(manager: SandboxManager, command: String): String? {
        if (STORAGE_PATHS.none { it in command }) return null
        val mount = manager.sharedStoragePath()
            ?: return "Shared storage is not reachable, so /mnt/shared is empty. $SHARED_STORAGE_REMEDY"
        return if ("/mnt/shared" in command) null
        else "Android shared storage (/sdcard) is $mount inside the sandbox."
    }

    private fun withStorageNote(envelope: String, note: String?): String {
        if (note == null) return envelope
        val result = runCatching { Json.parseToJsonElement(envelope).jsonObject }.getOrNull() ?: return envelope
        return JsonObject(result + ("warning" to JsonPrimitive(note))).toString()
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

    private suspend fun shellJobWait(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val jobId = args.job_id?.takeIf(String::isNotBlank)
            ?: return jsonError("shell_job_wait", "job_id is required")
        val timeoutMs = (args.timeout_ms ?: TERMINAL_DEFAULT_WAIT_MILLIS)
            .coerceIn(MIN_WAIT_JOB_MS, FOREGROUND_WAIT_MAX_MS)
        return withManager("shell_job_wait", managerProvider) { manager ->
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
        managerProvider: () -> SandboxManager?,
    ): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError("file_read", "path is required")
        val (readArgs, argError) = parseFileReadArgs(rawArgs)
        if (readArgs == null) return jsonError("file_read", argError ?: "Invalid arguments")
        return withManager("file_read", managerProvider) { manager ->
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

    private suspend fun fileWrite(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError("file_write", "path is required")
        val content = args.content
            ?: return jsonError("file_write", "content is required")
        if (content.toByteArray(Charsets.UTF_8).size > SHELL_FILE_WRITE_MAX_BYTES) {
            return jsonError("file_write", "content exceeds 1MB limit")
        }
        return withManager("file_write", managerProvider) { manager ->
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
        managerProvider: () -> SandboxManager?,
        multi: Boolean,
    ): String {
        val toolName = if (multi) "file_multi_edit" else "file_edit"
        val path = args.path?.takeIf(String::isNotBlank)
            ?: return jsonError(toolName, "path is required")
        val parsed = if (multi) parseFileMultiEditArgs(rawArgs) else parseFileEditArgs(rawArgs)
        val edits: List<ShellFileEdit> = parsed.getOrElse { error ->
            return jsonError(toolName, error.message ?: "invalid edit arguments")
        }
        return withManager(toolName, managerProvider) { manager ->
            val result = manager.fileEdit(path, edits, args.expected_sha256?.trim().orEmpty())
            result.error?.let { return@withManager jsonError(toolName, it, server = SERVER_NAME) }
            fileEditSuccessJson(SERVER_NAME, path, result, edits.size)
        }
    }

    private suspend fun fileGlob(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return jsonError("file_glob", "pattern is required")
        return withManager("file_glob", managerProvider) { manager ->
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

    private suspend fun fileGrep(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val pattern = args.pattern?.takeIf(String::isNotBlank)
            ?: return jsonError("file_grep", "pattern is required")
        val contextLines = (args.context ?: 0).coerceIn(0, SHELL_FILE_GREP_MAX_CONTEXT_LINES)
        val options = ShellGrepOptions(
            caseInsensitive = args.case_insensitive == true,
            context = contextLines,
        )
        return withManager("file_grep", managerProvider) { manager ->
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
