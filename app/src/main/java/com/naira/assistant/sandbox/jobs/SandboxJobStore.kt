package com.naira.assistant.sandbox.jobs

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.process.SandboxProcessIdentity
import com.naira.assistant.sandbox.process.SandboxProcessRunner
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Retained shell execution only; the generation/Room owner remains the caller's responsibility. */
internal class SandboxJobStore(
    private val directory: File,
    private val mutationMutex: Mutex,
    private val processBuilder: (String, String) -> ProcessBuilder,
    private val recoverProcess: suspend (SandboxProcessIdentity) -> Unit = {},
    /** Runs one started-under-lock process; tests substitute a fake instead of a real process. */
    private val runProcess: suspend (
        startLock: Mutex,
        builder: suspend () -> ProcessBuilder,
        timeoutMs: Int,
        onStarted: (SandboxProcessIdentity?) -> Unit,
        onOutput: ((String) -> Unit)?,
    ) -> SandboxManager.SandboxResult = { startLock, builder, timeoutMs, onStarted, onOutput ->
        SandboxProcessRunner.execute(builder, timeoutMs, startLock, onStarted, onOutput)
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val lock = Any()
    private val entries = linkedMapOf<String, SandboxJobEntry>()
    @Volatile private var initialized = false
    private var resetting = false
    private val files = SandboxJobFiles(directory)
    private val payloads = SandboxJobPayload(files)

    private suspend fun initialize() {
        if (initialized) return
        lifecycleMutex.withLock {
            if (initialized) return@withLock
            check(directory.isDirectory || directory.mkdirs()) { "Cannot create sandbox job directory" }
            for (file in directory.listFiles { file -> file.extension == "json" }.orEmpty()) {
                // One damaged metadata file must never take the whole terminal offline.
                val record = runCatching { readRecord(file) }.getOrNull()
                if (record == null) {
                    quarantine(file)
                    continue
                }
                val entry = SandboxJobEntry(record)
                if (record.state in SandboxJobLimits.LIVE_STATES) {
                    record.process?.let { recoverProcess(it) }
                    entry.record = record.copy(state = "interrupted", finishedAt = SandboxJobLimits.now(), process = null,
                        error = "App process restarted; this command was not reexecuted")
                    files.persist(entry)
                }
                synchronized(lock) { entries[record.jobId] = entry }
            }
            initialized = true
        }
    }

    private fun readRecord(file: File): SandboxJobRecord {
        check(file.length() <= SandboxJobLimits.MAX_METADATA_BYTES) { "Oversized sandbox job metadata" }
        val record = SandboxJobJson.decodeFromString<SandboxJobRecord>(file.readText(Charsets.UTF_8))
        check(file.nameWithoutExtension == record.jobId && UUID.fromString(record.jobId).toString() == record.jobId)
        return record
    }

    /** Moves a damaged metadata file out of the active job namespace so later starts do not retry it. */
    private fun quarantine(file: File) {
        try {
            val target = File(directory, "${file.name}.corrupt")
            if (target.exists()) target.delete()
            if (!file.renameTo(target)) file.delete()
        } catch (_: Exception) {
            // Leaving the damaged file is harmless as long as it never blocks startup.
        }
    }

    /** All rootfs writers must finish recovery before acquiring the mutation lock. */
    suspend fun recover() = withContext(Dispatchers.IO) { initialize() }

    suspend fun start(command: String, workdir: String, timeoutMs: Int, description: String): String {
        currentCoroutineContext().ensureActive()
        require(command.isNotBlank() && '\u0000' !in command && command.toByteArray().size <= ShellLimits.COMMAND_MAX_BYTES)
        require('\u0000' !in workdir && workdir.toByteArray().size <= ShellLimits.WORKDIR_MAX_BYTES)
        require(description.toByteArray().size <= 4096) { "Description exceeds 4096 UTF-8 bytes" }
        require(timeoutMs in 1..SandboxJobLimits.MAX_RUNTIME_MS) { "Runtime must be between 1ms and 24 hours" }
        initialize()
        var admitted: SandboxJobEntry? = null
        try {
            val result = withContext(NonCancellable + Dispatchers.IO) {
                synchronized(lock) {
                    check(!resetting) { "Sandbox reset is in progress" }
                    // Retained history has no lifetime quota. Only resident execution buffers are bounded.
                    check(entries.values.count { it.output != null } < SandboxJobLimits.MAX_ACTIVE_JOBS) {
                        "Sandbox already has ${SandboxJobLimits.MAX_ACTIVE_JOBS} active jobs or unpersisted results"
                    }
                    val entry = SandboxJobEntry(
                        SandboxJobRecord(
                            UUID.randomUUID().toString(), command, description,
                            workdir.ifBlank { "/home/naira" }, timeoutMs, SandboxJobLimits.now(),
                        ),
                        SandboxJobOutput(),
                    )
                    files.persist(entry)
                    entries[entry.record.jobId] = entry
                    admitted = entry
                    val execution = scope.launch(start = CoroutineStart.LAZY) { execute(entry) }
                    entry.job = execution
                    // A job cancelled before its body starts must still receive a terminal record.
                    execution.invokeOnCompletion { error -> synchronized(lock) {
                        if (entry.record.state in SandboxJobLimits.LIVE_STATES) finish(entry, error)
                        releasePersistedOutput(entry)
                    } }
                    execution.start()
                    payloads.of(entry).toString()
                }
            }
            currentCoroutineContext().ensureActive()
            return result
        } catch (error: Throwable) {
            // Stop is manager-owned even if admission's caller disappears before receiving the ID.
            admitted?.let { entry -> withContext(NonCancellable) {
                withTimeoutOrNull(5_000) { stopEntry(entry) }
            } }
            throw error
        }
    }

    private suspend fun execute(entry: SandboxJobEntry) {
        try {
            val timeoutMs = synchronized(lock) { entry.record.timeoutMs }
            val result = runProcess(
                // The rootfs mutation lock covers starting the process only. A job may run for
                // hours, and file edits, package commands and other jobs must not queue behind it
                // for that long. Rootfs deletion stops live jobs first, so a running process
                // never outlives the rootfs it was started from.
                mutationMutex,
                {
                    // A cancelled mutation must not start a guest process at all.
                    currentCoroutineContext().ensureActive()
                    val record = synchronized(lock) { entry.record }
                    processBuilder(record.command, record.workdir)
                },
                timeoutMs,
                { process -> synchronized(lock) {
                    entry.record = entry.record.copy(startedAt = SandboxJobLimits.now(), process = process)
                    files.persist(entry)
                } },
                { text -> synchronized(lock) {
                    entry.output!!.append(text)
                    if (System.nanoTime() - entry.checkpointNanos >= 1_000_000_000L) files.persist(entry)
                } },
            )
            synchronized(lock) {
                val state = when {
                    entry.record.state == "stopping" -> "stopped"
                    result.exitCode == 0 -> "succeeded"
                    result.stderr == "Timed out" -> "timed_out"
                    else -> "failed"
                }
                entry.record = entry.record.copy(
                    state = state,
                    exitCode = result.exitCode, error = result.stderr.takeIf { it.isNotEmpty() },
                    finishedAt = SandboxJobLimits.now(), process = null)
                files.persist(entry)
            }
        } catch (error: Throwable) {
            synchronized(lock) { finish(entry, error) }
        } finally {
            synchronized(lock) { releasePersistedOutput(entry) }
        }
    }

    private fun finish(entry: SandboxJobEntry, error: Throwable?) {
        entry.record = entry.record.copy(state = if (error is CancellationException) "stopped" else "failed",
            error = if (error is CancellationException) "Stopped" else error?.message ?: "Execution did not start",
            finishedAt = SandboxJobLimits.now(), process = null)
        // Failures remain queryable without escaping an independent SupervisorJob as an uncaught error.
        runCatching { files.persist(entry) }
    }

    private fun releasePersistedOutput(entry: SandboxJobEntry) {
        if (entry.record.state !in SandboxJobLimits.LIVE_STATES && entry.persistenceFailure == null) entry.output = null
    }

    suspend fun get(jobId: String): String = withContext(Dispatchers.IO) {
        initialize()
        synchronized(lock) { payloads.of(find(jobId)).toString() }
    }

    suspend fun list(offset: Int, limit: Int): String = withContext(Dispatchers.IO) {
        require(offset >= 0 && limit in 1..100)
        initialize()
        synchronized(lock) {
            val records = entries.values.sortedByDescending { it.record.createdAt }
            val page = records.drop(offset).take(limit)
            buildJsonObject {
                put("server", "Local Sandbox")
                put("jobs", buildJsonArray { page.forEach { add(payloads.of(it, summary = true)) } })
                put("has_more", offset.toLong() + page.size < records.size)
                put("next_offset", offset.toLong() + page.size)
                put("total", records.size)
            }.toString()
        }
    }

    suspend fun stop(jobId: String): String = withContext(Dispatchers.IO) {
        initialize()
        val entry = synchronized(lock) { find(jobId) }
        stopEntry(entry)
        synchronized(lock) { payloads.of(entry).toString() }
    }

    private suspend fun stopEntry(entry: SandboxJobEntry) {
        val execution = synchronized(lock) {
            if (entry.record.state in SandboxJobLimits.LIVE_STATES) {
                entry.record = entry.record.copy(state = "stopping")
                runCatching { files.persist(entry) }
                entry.job?.cancel()
            }
            entry.job
        }
        // Cancelling this wait does not cancel cleanup, which belongs to the execution job.
        execution?.join()
        synchronized(lock) {
            entry.persistenceFailure?.let { throw IOException(it) }
        }
    }

    suspend fun acknowledge(jobId: String): String = withContext(Dispatchers.IO) {
        initialize()
        synchronized(lock) {
            val entry = find(jobId)
            if (entry.record.acknowledgedAt == null || entry.persistenceFailure != null) {
                entry.record = entry.record.copy(acknowledgedAt = entry.record.acknowledgedAt ?: SandboxJobLimits.now())
                files.persist(entry)
                releasePersistedOutput(entry)
            }
            payloads.of(entry).toString()
        }
    }

    /** Refuse live executions and close admission while the caller deletes or replaces the rootfs. */
    suspend fun <T> whileIdle(action: suspend () -> T): T = withContext(Dispatchers.IO) {
        initialize()
        check(lifecycleMutex.tryLock()) { "Sandbox maintenance is in progress" }
        try {
            synchronized(lock) {
                check(!resetting) { "Sandbox maintenance is in progress" }
                check(entries.values.none {
                    it.record.state in SandboxJobLimits.LIVE_STATES || it.job?.isCompleted == false || it.persistenceFailure != null
                }) { "Stop active sandbox jobs before deleting the environment" }
                resetting = true
            }
            try {
                action()
            } finally {
                synchronized(lock) { resetting = false }
            }
        } finally {
            lifecycleMutex.unlock()
        }
    }

    /**
     * Stops every live job with admission closed, as [reset] does, but keeps the jobs and their
     * output. Used when the user confines the terminal again: a job started with shared storage
     * mounted would keep that mount until it ends.
     */
    suspend fun stopAll(): Int = withContext(NonCancellable + Dispatchers.IO) {
        initialize()
        lifecycleMutex.withLock {
            val live = synchronized(lock) {
                resetting = true
                entries.values.filter { it.record.state in SandboxJobLimits.LIVE_STATES }
            }
            try {
                // A job is already stopped when its persistence error surfaces, so one failure
                // must not leave the remaining jobs running.
                var persistenceFailure: IOException? = null
                live.forEach { entry ->
                    try {
                        stopEntry(entry)
                    } catch (error: IOException) {
                        persistenceFailure = error
                    }
                }
                persistenceFailure?.let { throw it }
                live.size
            } finally {
                synchronized(lock) { resetting = false }
            }
        }
    }

    /** Holds admission closed through rootfs deletion, while get/list remain available. */
    suspend fun <T> reset(action: suspend () -> T): T = withContext(NonCancellable + Dispatchers.IO) {
        initialize()
        lifecycleMutex.withLock {
            val live = synchronized(lock) {
                resetting = true
                entries.values.toList()
            }
            try {
                live.forEach { stopEntry(it) }
                action()
            } finally {
                synchronized(lock) { resetting = false }
            }
        }
    }

    private fun find(jobId: String): SandboxJobEntry = entries[jobId] ?: error("Unknown sandbox job: $jobId")
}
