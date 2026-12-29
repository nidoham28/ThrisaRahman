package com.naira.assistant.presentation.terminal.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** One durable terminal job as the management screen lists it. */
internal data class TerminalJobSummary(
    val jobId: String,
    val command: String,
    val description: String,
    val state: String,
    val outputBytes: Long,
    val exitCode: Int?,
    val errorMessage: String?,
)

/** Reads the `shell_job_list` envelope into the short summaries the terminal screen shows. */
internal object TerminalJobList {

    private val json = Json { ignoreUnknownKeys = true }

    /** Job states that are still executing and can be stopped. */
    val LIVE_STATES = setOf("running", "stopping", "settling")

    fun isLive(state: String): Boolean = state.lowercase() in LIVE_STATES

    /** Parses a `shell_job_list` envelope; a malformed or error envelope yields an empty list. */
    fun parse(raw: String): List<TerminalJobSummary> = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        if (root.containsKey("error")) return@runCatching emptyList()
        root["jobs"]?.jsonArray.orEmpty().mapNotNull { element ->
            val job = element as? JsonObject ?: return@mapNotNull null
            val jobId = job["job_id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            TerminalJobSummary(
                jobId = jobId,
                command = job["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                description = job["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                state = job["state"]?.jsonPrimitive?.contentOrNull ?: "unknown",
                outputBytes = job["output_bytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                exitCode = job["exit_code"]?.jsonPrimitive?.intOrNull,
                errorMessage = job["error_message"]?.jsonPrimitive?.contentOrNull,
            )
        }
    }.getOrDefault(emptyList())
}
