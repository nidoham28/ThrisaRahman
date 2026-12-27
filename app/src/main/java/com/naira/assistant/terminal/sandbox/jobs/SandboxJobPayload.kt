package com.naira.assistant.terminal.sandbox.jobs

import java.time.Instant
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Renders a job as the JSON envelope `terminal_management` returns for it. */
internal class SandboxJobPayload(private val files: SandboxJobFiles) {

    fun of(entry: SandboxJobEntry, summary: Boolean = false) = buildJsonObject {
        val record = entry.record
        put("job_id", record.jobId)
        put("server", "Local Sandbox")
        put("command", if (summary) record.command.take(256) else record.command)
        put("description", if (summary) record.description.take(256) else record.description)
        if (!summary) {
            put("workdir", record.workdir)
            put("output", files.retainedOutput(entry))
        }
        put("state", record.state)
        put("output_bytes", entry.output?.totalBytes ?: record.outputBytes)
        put("truncated", entry.output?.truncated ?: record.truncated)
        put("exit_code", record.exitCode?.let { JsonPrimitive(it) } ?: JsonNull)
        put("created_at", Instant.ofEpochMilli(record.createdAt).toString())
        record.startedAt?.let { put("started_at", Instant.ofEpochMilli(it).toString()) }
        record.finishedAt?.let { put("finished_at", Instant.ofEpochMilli(it).toString()) }
        record.acknowledgedAt?.let { put("acknowledged_at", Instant.ofEpochMilli(it).toString()) }
        record.error?.let { put("error_message", if (summary) it.take(256) else it) }
        put("timeout_ms", record.timeoutMs)
        entry.persistenceFailure?.let { put("persistence_error", it) }
        put("durable", entry.persistenceFailure == null)
    }
}
