package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolJson
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Bounded polling waits over durable sandbox jobs, for foreground shell runs and shell_job_wait. */
internal object TerminalJobWaiter {

    /** Whether a job payload reports a state a wait can stop on. */
    fun isTerminalPayload(raw: String): Boolean {
        if (raw.isBlank()) return false
        val obj = parseEnvelope(raw) ?: return false
        val state = jobPayloadString(obj, "state")?.lowercase()
        if (state != null) return state in TerminalCallBudget.jobStates
        return obj["error"] != null
    }

    /**
     * Starts the command as a durable job, then treats foreground execution as a bounded wait on
     * that same process: expiry returns ownership through `job_id` and never kills or replays it.
     */
    suspend fun foregroundExec(
        manager: SandboxManager,
        command: String,
        workdir: String,
        waitMs: Int,
        description: String,
    ): String {
        val startRaw = manager.startJob(command, workdir, TerminalCallBudget.BACKGROUND_JOB_MAX_MS, description)
        val start = parseEnvelope(startRaw) ?: return startRaw
        if (start["error"] != null) return startRaw
        val jobId = jobPayloadString(start, "job_id")
            ?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("shell_exec", "Sandbox started a job without returning job_id", command = command)
        return awaitCompletion(
            manager = manager,
            jobId = jobId,
            timeoutMs = waitMs,
            header = {
                put("type", "shell_exec")
                put("server", TerminalCallBudget.SERVER_NAME)
                put("command", command)
                put("job_id", jobId)
                put("durable", true)
            },
            onExpiry = { _, polled ->
                val (elapsed, snapshotRaw) = polled
                buildJsonObject {
                    put("type", "shell_exec")
                    put("server", TerminalCallBudget.SERVER_NAME)
                    put("command", command)
                    put("job_id", jobId)
                    put("background", true)
                    put("state", "running")
                    put("waited_ms", elapsed)
                    copySnapshotProgress(snapshotRaw, this)
                    put(
                        "note",
                        "Foreground wait expired; the same durable job is still running. " +
                            "Use shell_job_wait to await it. The command was not killed or restarted.",
                    )
                }.toString()
            },
        )
    }

    /**
     * Polls [manager.getJob] until the job ends or [timeoutMs] passes, with an exponential backoff.
     * [onExpiry] receives the elapsed wait and the latest polled snapshot, so the expiry envelope
     * says exactly what the last poll saw.
     */
    private suspend fun awaitCompletion(
        manager: SandboxManager,
        jobId: String,
        timeoutMs: Int,
        header: JsonObjectBuilder.() -> Unit,
        onExpiry: (jobId: String, Pair<Long, String?>) -> String,
    ): String {
        val startMs = System.currentTimeMillis()
        var pollMs = TerminalCallBudget.INITIAL_WAIT_POLL_MS
        var latestSnapshot: String? = null
        while (true) {
            currentCoroutineContext().ensureActive()
            val raw = runCatching { manager.getJob(jobId) }.getOrNull()
            if (raw != null) {
                latestSnapshot = raw
                if (isTerminalPayload(raw)) {
                    val result = runCatching { TerminalCallBudget.json.parseToJsonElement(raw) }.getOrNull()
                    return buildJsonObject {
                        header()
                        if (result != null) put("result", result) else put("result_raw", raw)
                    }.toString()
                }
            }
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed >= timeoutMs) return onExpiry(jobId, elapsed to latestSnapshot)
            delay(minOf(pollMs, (timeoutMs - elapsed).coerceAtLeast(1L)))
            pollMs = (pollMs * 2).coerceAtMost(TerminalCallBudget.MAX_WAIT_POLL_MS)
        }
    }

    /** Waits on an existing durable job and reports either its result or the running snapshot. */
    suspend fun waitOnJob(manager: SandboxManager, jobId: String, timeoutMs: Int): String = awaitCompletion(
        manager = manager,
        jobId = jobId,
        timeoutMs = timeoutMs,
        header = {
            put("type", "shell_job_wait")
            put("job_id", jobId)
        },
        onExpiry = { _, polled ->
            val (elapsed, snapshotRaw) = polled
            buildJsonObject {
                put("type", "shell_job_wait")
                put("job_id", jobId)
                put("state", "running")
                put("waited_ms", elapsed)
                put("timed_out", true)
                copySnapshotProgress(snapshotRaw, this)
                put(
                    "note",
                    "Job still running. Call shell_job_wait again to keep waiting, or " +
                        "shell_job_get for a one-shot look.",
                )
            }.toString()
        },
    )

    /**
     * Carries the output and progress counters of the last running snapshot into a timeout
     * envelope, so the client never loses everything written before the wait expired.
     */
    private fun copySnapshotProgress(snapshotRaw: String?, target: JsonObjectBuilder) {
        val snapshot: JsonObject = snapshotRaw?.let { parseEnvelope(it) } ?: return
        snapshot["output"]?.let { target.put("output", it) }
        snapshot["output_bytes"]?.let { target.put("output_bytes", it) }
        snapshot["truncated"]?.let { target.put("truncated", it) }
    }
}
