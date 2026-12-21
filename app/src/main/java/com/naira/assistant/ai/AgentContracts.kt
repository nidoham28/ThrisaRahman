package com.naira.assistant.ai

import com.naira.assistant.ai.chat.UIMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface AgentEvent {
    data class MessageUpdated(val message: UIMessage) : AgentEvent

    data class Retrying(val attempt: RetryAttempt) : AgentEvent

    data class Finished(val message: UIMessage, val reason: AgentFinishReason) : AgentEvent
}

sealed interface AgentFinishReason {
    data object Completed : AgentFinishReason

    data class AwaitingApproval(val toolCallIds: Set<String>) : AgentFinishReason

    data object Paused : AgentFinishReason

    data object StepLimitReached : AgentFinishReason
}

data class RetryPolicy(
    val maxRetries: Int,
    val initialDelay: Duration = 1.seconds,
    val retryOn: (Throwable) -> Boolean = ::isNetworkFailure,
) {
    companion object {
        val NONE = RetryPolicy(maxRetries = 0)

        val NETWORK = RetryPolicy(maxRetries = 3)
    }
}

data class RetryAttempt(
    val cause: Throwable,
    val retry: Int,
    val maxRetries: Int,
    val delay: Duration,
)

suspend fun <T> withRetry(
    policy: RetryPolicy,
    onRetry: suspend (RetryAttempt) -> Unit = {},
    block: suspend () -> T,
): T {
    var retries = 0
    while (true) {
        try {
            return block()
        } catch (error: Throwable) {
            currentCoroutineContext().ensureActive()
            if (error is CancellationException || retries >= policy.maxRetries || !policy.retryOn(error)) {
                throw error
            }
            retries++
            val backoff = policy.initialDelay * (1 shl (retries - 1))
            onRetry(RetryAttempt(error, retries, policy.maxRetries, backoff))
            delay(backoff)
        }
    }
}

private fun isNetworkFailure(error: Throwable): Boolean {
    var current: Throwable? = error
    val visited = mutableSetOf<Throwable>()
    while (current != null && visited.add(current)) {
        if (current is IOException) return true
        current = current.cause
    }
    return false
}
