package com.naira.assistant.ai.agent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import com.naira.assistant.ai.AgentModelProvider
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.core.Tool
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart

/**
 * Input for a single agent run.
 *
 * When the last entry of [messages] is an assistant message, the run continues from it: tool calls that
 * are still pending on that message are executed first (for example after approval), then the model is
 * requested; otherwise a new assistant message is created. A run produces only this one assistant message;
 * every other message is read-only and is never rewritten.
 */
internal data class AgentRequest(
    val provider: AgentModelProvider,
    val messages: List<UIMessage>,
    val tools: List<Tool> = emptyList(),
    val stream: Boolean = true,
    /** Maximum number of model requests */
    val maxSteps: Int = 256,
    val retry: RetryPolicy = RetryPolicy.NONE,
    /** Maximum number of explicitly declared safe tool calls executed in parallel within the same batch. */
    val maxParallelToolCalls: Int = 1,
    /** Timeout limit for a single client-side tool call. */
    val toolTimeoutMillis: Long = 60_000,
)

/** Hook points where the caller can intervene at each stage of the loop */
internal interface AgentHooks {
    /**
     * Called before every model request; returns the messages and parameters actually sent in this step.
     * The system prompt, context trimming, and input conversion all happen here.
     *
     * [messages] is the history plus this run's assistant message; it is not included while the first
     * step has no content yet. The tools in the returned [StepRequest.params] are replaced with
     * [AgentRequest.tools], so the tools declared to the model and the tools that can be executed are
     * always the same set.
     */
    suspend fun prepareStep(messages: List<UIMessage>): StepRequest

    /**
     * Called before every update emitted during generation; the return value is used only for that single
     * [AgentEvent.MessageUpdated] and is never written back into the loop's internal state. Suitable for
     * transforms that must be shown while streaming but only truly processed when the step ends, such as
     * think tags; [newPartsFrom] has the same meaning as in [finishStep].
     */
    suspend fun previewStep(message: UIMessage, newPartsFrom: Int): UIMessage = message

    /**
     * Called after each step finishes generating and before tools are executed; the return value becomes
     * the result of this step.
     *
     * The part at index [newPartsFrom] and everything after it were newly generated in this step; earlier
     * parts come from previous steps and have already been processed once.
     */
    suspend fun finishStep(message: UIMessage, newPartsFrom: Int): UIMessage = message

    /**
     * Called before the model request and before [prepareStep]; returns the parts to append to the end of
     * this run's assistant message, usually [UIMessagePart.Notice].
     *
     * Only called when it is the model's turn to reply: when a new round starts, after a batch of tools has
     * finished executing, or when the message ends with a notice. It is not called when continuing an
     * existing reply, otherwise the appended content would become a new round. The returned parts are
     * written back to the message immediately, so the caller should not return them again.
     */
    suspend fun pendingParts(): List<UIMessagePart> = emptyList()

    /**
     * Called after a batch of tools has finished executing and before the model is requested again;
     * returning true ends this run with [AgentFinishReason.Paused].
     *
     * At this point every tool call on [message] already has a result, so the caller can rewrite the
     * history here (for example by compacting the context) and then start the next run.
     */
    suspend fun shouldPause(message: UIMessage): Boolean = false
}

internal data class StepRequest(
    val messages: List<UIMessage>,
    val params: AssistantGenerationParams,
)

sealed interface AgentEvent {
    /** Latest content of this run's assistant message; the id stays the same for the whole run */
    data class MessageUpdated(val message: UIMessage) : AgentEvent

    /** The request failed and is about to be retried; a later [MessageUpdated] means the retry returned content */
    data class Retrying(val attempt: RetryAttempt) : AgentEvent

    /** The run finished; always the last event. On error an exception is thrown instead and this event is not emitted */
    data class Finished(val message: UIMessage, val reason: AgentFinishReason) : AgentEvent
}

sealed interface AgentFinishReason {
    /** The model did not call any tools in the last step */
    data object Completed : AgentFinishReason

    /** Some tools are waiting for user approval; write the approval results, then run once more with this message to continue */
    data class AwaitingApproval(val toolCallIds: Set<String>) : AgentFinishReason

    /** [AgentHooks.shouldPause] asked to stop: tools have all been executed but the model has not replied yet; run once more to continue */
    data object Paused : AgentFinishReason

    /** [AgentRequest.maxSteps] was reached: the tools called in the last step have been executed, but the model has not replied yet */
    data object StepLimitReached : AgentFinishReason
}

/**
 * Runs the agent loop: request the model -> execute tools -> request the model again, until the model stops
 * calling tools, some tool needs approval, the caller asks to pause, or the step limit is reached.
 *
 * Tools are executed in call order by default; only consecutive calls explicitly marked as parallel-safe run
 * concurrently. If any tool needs approval, all tools in that batch wait and are executed together after approval.
 * The returned Flow does not switch dispatchers: provider requests and tool execution run in the collector's
 * context, so the caller should use flowOn when needed.
 * On cancellation the exception is thrown directly; the last [AgentEvent.MessageUpdated] is the state right before
 * cancellation, including the results of every tool that had already finished executing.
 */
internal fun runAgent(request: AgentRequest, hooks: AgentHooks): Flow<AgentEvent> = flow {
    require(request.maxSteps > 0) { "maxSteps must be positive" }
    require(request.maxParallelToolCalls > 0) { "maxParallelToolCalls must be positive" }
    require(request.toolTimeoutMillis > 0) { "toolTimeoutMillis must be positive" }
    require(request.tools.all { it.executionTimeoutMillis == null || it.executionTimeoutMillis > 0 }) {
        "Tool executionTimeoutMillis must be positive when specified"
    }
    AgentLoop(request, hooks, this).run()
}
