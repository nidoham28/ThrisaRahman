package com.naira.assistant.ai.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Retry policy for failed model requests: retry at most [maxRetries] times, with the wait starting at
 * [initialDelay] and doubling each time.
 *
 * By default only [IOException] is retried, i.e. network faults such as being unable to connect, timeouts, and
 * connections dropped halfway through reading.
 */
data class RetryPolicy(
    val maxRetries: Int,
    val initialDelay: Duration = 1.seconds,
    val retryOn: (Throwable) -> Boolean = { it is IOException },
) {
    companion object {
        val NONE = RetryPolicy(maxRetries = 0)

        /** Automatic network retry: at most 3 times, with 1s, 2s, and 4s intervals */
        val NETWORK = RetryPolicy(maxRetries = 3)
    }
}

/** Retry [retry] (out of [maxRetries]) starts after [delay]; [cause] is the reason the previous attempt failed */
data class RetryAttempt(
    val cause: Throwable,
    val retry: Int,
    val maxRetries: Int,
    val delay: Duration,
)

/**
 * Executes [block] according to [policy]: on failure, when a retry is allowed, [onRetry] is called first, then
 * [block] runs again after the wait.
 */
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
            // When the user stops generation, the underlying connection may also end with IOException("canceled");
            // check the coroutine state first so cancellation is never treated as a network hiccup and restarted.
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
