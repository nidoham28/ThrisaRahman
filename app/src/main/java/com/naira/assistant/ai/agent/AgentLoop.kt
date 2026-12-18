package com.naira.assistant.ai.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.sum
import com.naira.assistant.ai.chat.StreamChunkHandler
import com.naira.assistant.ai.chat.ToolApprovalState
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.finishReasoning
import com.naira.assistant.ai.util.json
import com.naira.assistant.ai.AssistantGenerationParams
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// A tool with empty output is treated as not having run, so every following step would run it again; use
// placeholder text instead
private const val EMPTY_TOOL_OUTPUT = "(no output)"

private class StreamChunkHandlingException(override val cause: Throwable) : RuntimeException(cause)

private data class ToolExecutionCompletion(
    val tool: UIMessagePart.Tool,
    val output: List<UIMessagePart>,
)

internal class AgentLoop(
    private val request: AgentRequest,
    private val hooks: AgentHooks,
    private val events: FlowCollector<AgentEvent>,
) {
    private val history: List<UIMessage>

    // This run's assistant message; a new run creates it only at the first model request
    private var message: UIMessage?

    init {
        val last = request.messages.lastOrNull()
        if (last?.role == MessageRole.ASSISTANT) {
            history = request.messages.dropLast(1)
            message = last
        } else {
            history = request.messages
            message = null
        }
    }

    suspend fun run() {
        var steps = 0
        while (true) {
            val current = message
            var toolsExecuted = false
            if (current != null && current.getTools().any { !it.isExecuted }) {
                val pending = requestApprovals(current)
                if (pending.isNotEmpty()) return finish(AgentFinishReason.AwaitingApproval(pending))
                executeTools()
                toolsExecuted = true
            } else if (current != null && steps > 0) {
                return finish(AgentFinishReason.Completed)
            }
            if (steps == request.maxSteps) return finish(AgentFinishReason.StepLimitReached)
            // Ask only right after tools ran: resuming from a message whose tools are already executed must not
            // ask, otherwise running again after a pause would pause again immediately
            if (toolsExecuted && hooks.shouldPause(checkNotNull(message))) return finish(AgentFinishReason.Paused)
            generateStep()
            steps++
        }
    }

    // Decide from the tool definition whether a new call needs approval and mark those as Pending;
    // returns the calls that are still waiting for approval
    private suspend fun requestApprovals(current: UIMessage): Set<String> {
        val updated = current.copy(
            parts = current.parts.map { part ->
                if (part is UIMessagePart.Tool && !part.isExecuted &&
                    part.approvalState == ToolApprovalState.Auto &&
                    findTool(part.toolName)?.needsApproval?.invoke(part.inputAsJson()) == true
                ) {
                    part.copy(approvalState = ToolApprovalState.Pending)
                } else {
                    part
                }
            }
        )
        if (updated != current) update(updated)
        return updated.getTools().filter { it.isPending }.mapTo(LinkedHashSet()) { it.toolCallId }
    }

    private suspend fun generateStep() {
        appendPendingParts()
        val current = message
        val step = hooks.prepareStep(if (current == null) history else history + current)
        val params = step.params.copy(tools = request.tools)
        // A message created only to hold appended parts has no model id yet
        val base = current?.let { it.copy(modelId = it.modelId ?: params.model.id) } ?: UIMessage(
            role = MessageRole.ASSISTANT,
            parts = emptyList(),
            modelId = params.model.id,
        )
        val generated = if (request.stream) {
            stream(step.messages, params, base)
        } else {
            generate(step.messages, params, base)
        }
        update(hooks.finishStep(generated, newPartsFrom = base.parts.size).copy(finishedAt = now()))
    }

    // When continuing a normal reply, the last part is not an executed tool or a notice; appending in that
    // case would turn the continuation into a new round
    private suspend fun appendPendingParts() {
        val current = message
        if (current != null && !current.parts.lastOrNull().isModelsTurn()) return
        val parts = hooks.pendingParts()
        if (parts.isEmpty()) return
        val base = current ?: UIMessage(role = MessageRole.ASSISTANT, parts = emptyList())
        update(base.copy(parts = base.parts + parts))
    }

    private suspend fun stream(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
        base: UIMessage,
    ): UIMessage {
        // Multi-step tool calling reuses the same assistant message, so usage and elapsed time already on the
        // message come from previous steps. This step starts from cleared stats (merge only fits snapshots from
        // a single request) and then accumulates with the previous steps.
        val stepStart = base.copy(usage = null, generationTimeMs = null)
        return try {
            withRetry(request.retry, onRetry = { events.emit(AgentEvent.Retrying(it)) }) {
                // Each retry re-merges from the message as it was when this step began, so a retry response is
                // never appended after the half-finished reply already shown; every attempt shares the same
                // message id, so the caller can simply overwrite.
                val handler = StreamChunkHandler(params.model)
                var attempt = stepStart
                var firstChunk: TimeMark? = null
                request.provider.streamText(messages, params).collect { chunk ->
                    try {
                        val mark = firstChunk ?: TimeSource.Monotonic.markNow().also { firstChunk = it }
                        attempt = handler.handle(listOf(attempt), chunk).single()
                        preview(attempt.withStepStats(base, mark.elapsedNow()), newPartsFrom = base.parts.size)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // A merge failure or a downstream failure is not a network fault, so the model request
                        // must not be replayed
                        throw StreamChunkHandlingException(e)
                    }
                }
                attempt.withStepStats(base, firstChunk?.elapsedNow() ?: Duration.ZERO)
            }
        } catch (e: StreamChunkHandlingException) {
            throw e.cause
        }
    }

    private suspend fun generate(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
        base: UIMessage,
    ): UIMessage {
        // Non-streaming gives no time-to-first-token, so only the total request time of the last attempt is measured
        var requestMark = TimeSource.Monotonic.markNow()
        val result = withRetry(request.retry, onRetry = { events.emit(AgentEvent.Retrying(it)) }) {
            requestMark = TimeSource.Monotonic.markNow()
            request.provider.generateText(messages, params)
        }
        val requestTime = requestMark.elapsedNow()
        // Like streaming, only append parts and never merge into text or reasoning from previous steps; otherwise
        // everything after newPartsFrom would no longer be exclusively this step's content.
        // A request has only one usage; keep it null when not returned so accumulation reuses previous steps' stats
        val generated = base.copy(
            parts = base.parts + result.message.parts,
            annotations = result.message.annotations.ifEmpty { base.annotations },
            modelId = params.model.id,
            usage = result.usage,
        ).finishReasoning().withStepStats(base, requestTime)
        preview(generated, newPartsFrom = base.parts.size)
        return generated
    }

    // Parallelism is opt-in per tool; sequential tools form barriers between independent batches.
    private suspend fun executeTools() {
        val tools = checkNotNull(message).getTools().filter { !it.isExecuted }
        var index = 0
        while (index < tools.size) {
            if (!isParallelizable(tools[index])) {
                executeAndUpdate(tools[index])
                index++
                continue
            }

            val parallelBatch = buildList {
                while (index < tools.size && isParallelizable(tools[index])) {
                    add(tools[index])
                    index++
                }
            }
            parallelBatch.chunked(request.maxParallelToolCalls).forEach { batch ->
                executeParallelBatch(batch)
            }
        }
    }

    private fun isParallelizable(tool: UIMessagePart.Tool): Boolean =
        findTool(tool.toolName)?.parallelizable == true

    private suspend fun executeAndUpdate(tool: UIMessagePart.Tool) {
        val runs = tool.approvalState == ToolApprovalState.Auto ||
            tool.approvalState == ToolApprovalState.Approved
        if (runs) {
            updateTool(tool.toolCallId) {
                it.copy(startedAt = Clock.System.now(), finishedAt = null)
            }
        }
        val output = execute(tool)
        updateTool(tool.toolCallId) {
            it.copy(output = output, finishedAt = if (runs) Clock.System.now() else it.finishedAt)
        }
    }

    private suspend fun executeParallelBatch(batch: List<UIMessagePart.Tool>) {
        batch.forEach { tool ->
            if (tool.approvalState == ToolApprovalState.Auto ||
                tool.approvalState == ToolApprovalState.Approved
            ) {
                updateTool(tool.toolCallId) {
                    it.copy(startedAt = Clock.System.now(), finishedAt = null)
                }
            }
        }

        val completions = Channel<ToolExecutionCompletion>(Channel.RENDEZVOUS)
        val scope = CoroutineScope(currentCoroutineContext())
        val jobs = batch.map { tool ->
            scope.launch {
                completions.send(ToolExecutionCompletion(tool, execute(tool)))
            }
        }
        try {
            repeat(batch.size) {
                val completion = completions.receive()
                val runs = completion.tool.approvalState == ToolApprovalState.Auto ||
                    completion.tool.approvalState == ToolApprovalState.Approved
                updateTool(completion.tool.toolCallId) {
                    it.copy(
                        output = completion.output,
                        finishedAt = if (runs) Clock.System.now() else it.finishedAt,
                    )
                }
            }
            jobs.joinAll()
        } finally {
            jobs.forEach { it.cancel() }
            completions.cancel()
        }
    }

    private suspend fun updateTool(toolCallId: String, transform: (UIMessagePart.Tool) -> UIMessagePart.Tool) {
        val current = checkNotNull(message)
        update(
            current.copy(
                parts = current.parts.map { part ->
                    if (part is UIMessagePart.Tool && part.toolCallId == toolCallId) transform(part) else part
                }
            )
        )
    }

    private suspend fun execute(tool: UIMessagePart.Tool): List<UIMessagePart> =
        when (val state = tool.approvalState) {
            is ToolApprovalState.Denied -> errorOutput(
                "Tool execution denied by user. Reason: ${state.reason.ifBlank { "No reason provided" }}"
            )

            is ToolApprovalState.Answered -> listOf(UIMessagePart.Text(state.answer))
            ToolApprovalState.Auto, ToolApprovalState.Approved -> runTool(tool)
            ToolApprovalState.Pending -> error("Tool ${tool.toolCallId} is still waiting for approval")
        }

    private suspend fun runTool(tool: UIMessagePart.Tool): List<UIMessagePart> = try {
        val definition = findTool(tool.toolName)
            ?: return errorOutput("Tool ${tool.toolName} not found.")
        val args = runCatching { json.parseToJsonElement(tool.input.ifBlank { "{}" }) }
            .getOrElse {
                return errorOutput("Invalid tool arguments JSON for ${tool.toolName}.")
            }
        val timeoutMillis = definition.executionTimeoutMillis ?: request.toolTimeoutMillis
        val output = withTimeoutOrNull(timeoutMillis) {
            definition.execute(args)
        } ?: return errorOutput(
            "Tool '${tool.toolName}' timed out after $timeoutMillis ms and was cancelled."
        )
        output.ifEmpty { listOf(UIMessagePart.Text(EMPTY_TOOL_OUTPUT)) }
    } catch (e: CancellationException) {
        // Cancellation must propagate upward, otherwise stopping generation would be misreported as a tool failure
        throw e
    } catch (e: Exception) {
        errorOutput("Tool execution failed (${e.javaClass.simpleName.ifBlank { "Exception" }}).")
    }

    private fun findTool(name: String) = request.tools.find { it.name == name }

    private suspend fun update(updated: UIMessage) {
        message = updated
        events.emit(AgentEvent.MessageUpdated(updated))
    }

    // Mid-generation content is sent only to the caller; until this step finishes, the loop keeps merging from
    // the original content
    private suspend fun preview(generating: UIMessage, newPartsFrom: Int) {
        events.emit(AgentEvent.MessageUpdated(hooks.previewStep(generating, newPartsFrom)))
    }

    private suspend fun finish(reason: AgentFinishReason) {
        events.emit(AgentEvent.Finished(checkNotNull(message), reason))
    }
}

private fun UIMessagePart?.isModelsTurn() =
    (this is UIMessagePart.Tool && isExecuted) || this is UIMessagePart.Notice

private fun errorOutput(error: String): List<UIMessagePart> =
    listOf(UIMessagePart.Text(buildJsonObject { put("error", error) }.toString()))

// Accumulate this step's usage and generation time onto previous steps' stats; the receiver carries only this step's usage
private fun UIMessage.withStepStats(stepBase: UIMessage, stepTime: Duration): UIMessage = copy(
    usage = stepBase.usage.sum(usage),
    generationTimeMs = (stepBase.generationTimeMs ?: 0L) + stepTime.inWholeMilliseconds,
    // Context occupancy only reflects the last request, while usage is a multi-step accumulated value; when this
    // step returned no usage, keep the previous steps' value
    lastUsage = usage ?: stepBase.lastUsage,
    stepCount = (stepBase.stepCount ?: 0) + 1,
)

private fun now() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
