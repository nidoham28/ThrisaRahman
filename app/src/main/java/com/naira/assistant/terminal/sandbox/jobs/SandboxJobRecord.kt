package com.naira.assistant.terminal.sandbox.jobs

import com.naira.assistant.terminal.sandbox.process.SandboxProcessIdentity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Limits and shared state names of durable sandbox jobs. */
internal object SandboxJobLimits {
    const val MAX_RUNTIME_MS = 86_400_000
    const val MAX_ACTIVE_JOBS = 16
    const val MAX_METADATA_BYTES = 1_048_576L
    val LIVE_STATES = setOf("running", "stopping", "settling")

    fun now(): Long = System.currentTimeMillis()
}

internal val SandboxJobJson: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Metadata is separate from the bounded output file, so listing never loads output bodies. */
@Serializable
internal data class SandboxJobRecord(
    val jobId: String,
    val command: String,
    val description: String,
    val workdir: String,
    val timeoutMs: Int,
    val createdAt: Long,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val acknowledgedAt: Long? = null,
    val state: String = "running",
    val exitCode: Int? = null,
    val error: String? = null,
    val process: SandboxProcessIdentity? = null,
    val outputBytes: Long = 0,
    val truncated: Boolean = false,
    val outputSlot: Int = 0,
)
