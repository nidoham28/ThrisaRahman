package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolJson
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Budgets and shared values of one terminal tool call. */
internal object TerminalCallBudget {
    const val SERVER_NAME = "Local Sandbox"
    const val BACKGROUND_JOB_MAX_MS = 7_200_000
    const val MIN_WAIT_JOB_MS = 1_000
    const val FOREGROUND_WAIT_MAX_MS = 295_000
    const val CALL_TIMEOUT_MS = 320_000L
    const val INITIAL_WAIT_POLL_MS = 500L
    const val MAX_WAIT_POLL_MS = 5_000L

    val jobStates = setOf("succeeded", "failed", "timed_out", "stopped", "interrupted")

    val json = Json { ignoreUnknownKeys = true }
}

/**
 * Runs [block] under the tool's call budget. A budget that runs out is an execution failure
 * the model can act on, not a cancellation of its caller: the exception a timeout raises is a
 * CancellationException, and letting it escape silently ends the whole agent turn instead of
 * returning a result.
 */
internal suspend fun withCallBudget(
    timeoutMs: Long,
    action: String,
    block: suspend () -> String,
): String = try {
    withTimeout(timeoutMs) { block() }
} catch (timedOut: TimeoutCancellationException) {
    // If the enclosing coroutine is the one being cancelled, the timeout is incidental.
    if (!currentCoroutineContext().isActive) throw timedOut
    ShellToolJson.error(
        action,
        "Timed out after ${timeoutMs / 1_000} seconds. A background job may still be " +
            "holding the terminal: stop it with shell_job_stop, or narrow the request, then retry.",
    )
}

/** Reads the string value of one key in a parsed job payload, or null. */
internal fun jobPayloadString(payload: kotlinx.serialization.json.JsonObject, key: String): String? =
    (payload[key] as? JsonPrimitive)?.content

/** Parses one envelope as an object, or null when it is not JSON. */
internal fun parseEnvelope(raw: String): kotlinx.serialization.json.JsonObject? =
    runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
