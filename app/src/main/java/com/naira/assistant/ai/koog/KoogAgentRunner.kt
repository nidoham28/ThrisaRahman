package com.naira.assistant.ai.koog

import ai.koog.agents.core.agent.AIAgent
import ai.koog.agents.core.agent.config.AIAgentConfig
import ai.koog.agents.core.agent.context.AIAgentFunctionalContext
import ai.koog.agents.core.agent.functionalStrategy
import ai.koog.agents.core.environment.ToolResultKind
import ai.koog.agents.core.environment.ReceivedToolResult
import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.agents.core.tools.ToolRegistry as KoogToolRegistry
import ai.koog.prompt.Prompt
import ai.koog.prompt.dsl.ModerationResult
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.model.PromptExecutor
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.RequestMetaInfo
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.streaming.StreamFrame
import com.naira.assistant.ai.AgentEvent
import com.naira.assistant.ai.AgentFinishReason
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.RetryPolicy
import com.naira.assistant.ai.withRetry
import com.naira.assistant.ai.chat.StreamChunkHandler
import com.naira.assistant.ai.chat.ToolApprovalState
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.finishReasoning
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.Tool as AiTool
import com.naira.assistant.ai.core.sum
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.util.encodeBase64
import com.naira.assistant.ai.util.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val EMPTY_TOOL_OUTPUT = "(no output)"

private class StreamChunkHandlingException(cause: Throwable) : RuntimeException(
    "Failed to merge streaming chunk: ${cause.message ?: cause::class.simpleName}",
    cause,
)

private data class ToolExecutionCompletion(
    val tool: UIMessagePart.Tool,
    val output: List<UIMessagePart>,
)

internal data class KoogAgentRequest(
    val setting: KoogChatSettings,
    val model: Model,
    val params: AssistantGenerationParams,
    val llmModel: LLModel,
    val messages: List<UIMessage>,
    val tools: List<AiTool>,
    val toolRegistry: KoogToolRegistry,
    val stream: Boolean,
    val maxSteps: Int,
    val maxParallelToolCalls: Int,
    val toolTimeoutMillis: Long,
    val retryPolicy: RetryPolicy = RetryPolicy.NETWORK,
    val googleThoughtSignatures: GoogleThoughtSignatureStore? = null,
)

internal suspend fun runKoogAgent(
    request: KoogAgentRequest,
    events: FlowCollector<AgentEvent>,
    clientFactory: ((KoogChatSettings, GoogleThoughtSignatureStore?) -> LLMClient)? = null,
) {
    require(request.maxSteps > 0) { "maxSteps must be positive" }
    require(request.maxParallelToolCalls > 0) { "maxParallelToolCalls must be positive" }
    require(request.toolTimeoutMillis > 0) { "toolTimeoutMillis must be positive" }
    require(request.tools.all { it.executionTimeoutMillis == null || it.executionTimeoutMillis > 0 }) {
        "Tool executionTimeoutMillis must be positive when specified"
    }

    val client = clientFactory?.invoke(request.setting, request.googleThoughtSignatures)
        ?: createKoogClient(request.setting, request.googleThoughtSignatures)
    val executor = KoogClientPromptExecutor(client)
    val execution = KoogAgentExecution(request, events)
    val strategy = functionalStrategy<String, String>("naira-koog-assistant") {
        execution.run(this)
        "done"
    }
    val agent = AIAgent(
        promptExecutor = executor,
        agentConfig = AIAgentConfig(
            prompt = encodeKoogPrompt(request.messages, request.params, request.setting),
            model = request.llmModel,
            maxAgentIterations = request.maxSteps,
        ),
        strategy = strategy,
        toolRegistry = request.toolRegistry,
    )
    try {
        agent.run("run")
    } finally {
        agent.close()
        executor.close()
    }
}

internal class KoogClientPromptExecutor(
    private val client: LLMClient,
    private val maxOutputTokens: Int? = null,
) : PromptExecutor() {
    override suspend fun execute(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Message.Assistant = client.execute(
        prompt.withOptionalOutputBudget(maxOutputTokens),
        model,
        tools,
    )

    override fun executeStreaming(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Flow<StreamFrame> = client.executeStreaming(
        prompt.withOptionalOutputBudget(maxOutputTokens),
        model,
        tools,
    )

    override suspend fun moderate(prompt: Prompt, model: LLModel): ModerationResult {
        throw UnsupportedOperationException("Assistant requests do not support moderation.")
    }

    override fun close() {
        client.close()
    }
}

private class KoogAgentExecution(
    private val request: KoogAgentRequest,
    private val events: FlowCollector<AgentEvent>,
) {
    private var message: UIMessage?
    private var steps = 0

    init {
        val last = request.messages.lastOrNull()
        message = if (last?.role == MessageRole.ASSISTANT) last else null
    }

    suspend fun run(context: AIAgentFunctionalContext) {
        while (true) {
            val current = message
            if (current != null && current.getTools().any { !it.isExecuted }) {
                val pending = requestApprovals(current)
                if (pending.isNotEmpty()) return finish(AgentFinishReason.AwaitingApproval(pending))
                val executedIds = executeTools(context)
                appendToolResultsToPrompt(context, executedIds)
            } else if (current != null && steps > 0) {
                return finish(AgentFinishReason.Completed)
            }
            if (steps == request.maxSteps) return finish(AgentFinishReason.StepLimitReached)
            generateStep(context)
            steps++
        }
    }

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
            },
        )
        if (updated != current) update(updated)
        return updated.getTools().filter { it.isPending }.mapTo(LinkedHashSet()) { it.toolCallId }
    }

    private suspend fun generateStep(context: AIAgentFunctionalContext) {
        val current = message
        val params = request.params.copy(
            model = request.model,
            tools = request.tools,
        )
        val base = current?.let { it.copy(modelId = it.modelId ?: params.model.id) } ?: UIMessage(
            role = MessageRole.ASSISTANT,
            parts = emptyList(),
            modelId = params.model.id,
        )
        val generated = if (request.stream) {
            stream(context, params, base)
        } else {
            generate(context, params, base)
        }
        update(generated.copy(finishedAt = now()))
    }

    private suspend fun stream(
        context: AIAgentFunctionalContext,
        params: AssistantGenerationParams,
        base: UIMessage,
    ): UIMessage {
        val stepStart = base.copy(usage = null, generationTimeMs = null)
        val generated = withRetry(
            request.retryPolicy,
            onRetry = { events.emit(AgentEvent.Retrying(it)) },
        ) {
            val handler = StreamChunkHandler(params.model)
            var attempt = stepStart
            var firstChunk: TimeMark? = null
            context.llm.writeSession {
                changeLLMParams(params.toKoogParams(request.setting.apiType))
            }
            val chunks = context.llm.readSession {
                requestLLMStreaming()
            }.toStreamChunks(request.setting.apiType, request.googleThoughtSignatures)
            chunks.collect { chunk ->
                try {
                    val mark = firstChunk ?: TimeSource.Monotonic.markNow().also { firstChunk = it }
                    attempt = handler.handle(listOf(attempt), chunk).single()
                    preview(attempt.withStepStats(base, mark.elapsedNow()))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    throw StreamChunkHandlingException(e)
                }
            }
            attempt.withStepStats(base, firstChunk?.elapsedNow() ?: Duration.ZERO)
        }
        appendAssistantToPrompt(context, generated, base.parts.size)
        return generated
    }

    private suspend fun generate(
        context: AIAgentFunctionalContext,
        params: AssistantGenerationParams,
        base: UIMessage,
    ): UIMessage {
        var requestMark = TimeSource.Monotonic.markNow()
        val response = withRetry(
            request.retryPolicy,
            onRetry = { events.emit(AgentEvent.Retrying(it)) },
        ) {
            requestMark = TimeSource.Monotonic.markNow()
            context.llm.writeSession {
                changeLLMParams(params.toKoogParams(request.setting.apiType))
            }
            context.llm.readSession { requestLLM() }
        }
        val requestTime = requestMark.elapsedNow()
        val result = response.toGenerationResult(request.setting, params.model.modelId)
        val generated = base.copy(
            parts = base.parts + result.message.parts,
            annotations = result.message.annotations.ifEmpty { base.annotations },
            modelId = params.model.id,
            usage = result.usage,
        ).finishReasoning().withStepStats(base, requestTime)
        preview(generated)
        context.llm.writeSession {
            appendPrompt { message(response) }
        }
        return generated
    }

    private suspend fun appendAssistantToPrompt(
        context: AIAgentFunctionalContext,
        generated: UIMessage,
        newPartsFrom: Int,
    ) {
        val newParts = generated.parts.drop(newPartsFrom)
        val assistant = UIMessage(role = MessageRole.ASSISTANT, parts = newParts)
            .toKoogMessages(request.setting.apiType)
            .firstOrNull() as? Message.Assistant
            ?: return
        context.llm.writeSession {
            appendPrompt { message(assistant) }
        }
    }

    private suspend fun appendToolResultsToPrompt(
        context: AIAgentFunctionalContext,
        executedIds: List<String>,
    ) {
        if (executedIds.isEmpty()) return
        val idSet = executedIds.toSet()
        val current = message ?: return
        val results = current.getTools()
            .filter { it.isExecuted && it.toolCallId in idSet }
            .map { it.toKoogToolResult() }
        if (results.isEmpty()) return
        context.llm.writeSession {
            appendPrompt {
                message(Message.User(parts = results, metaInfo = RequestMetaInfo(Clock.System.now())))
            }
        }
    }

    private suspend fun executeTools(context: AIAgentFunctionalContext): List<String> {
        val tools = checkNotNull(message).getTools().filter { !it.isExecuted }
        val executedIds = mutableListOf<String>()
        var index = 0
        while (index < tools.size) {
            if (!isParallelizable(tools[index])) {
                val tool = tools[index]
                executeAndUpdate(context, tool)
                executedIds += tool.toolCallId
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
                executeParallelBatch(context, batch)
                executedIds += batch.map { it.toolCallId }
            }
        }
        return executedIds
    }

    private fun isParallelizable(tool: UIMessagePart.Tool): Boolean =
        findTool(tool.toolName)?.parallelizable == true

    private suspend fun executeAndUpdate(
        context: AIAgentFunctionalContext,
        tool: UIMessagePart.Tool,
    ) {
        val runs = tool.approvalState == ToolApprovalState.Auto ||
            tool.approvalState == ToolApprovalState.Approved
        if (runs) {
            updateTool(tool.toolCallId) {
                it.copy(startedAt = Clock.System.now(), finishedAt = null)
            }
        }
        val output = execute(context, tool)
        updateTool(tool.toolCallId) {
            it.copy(output = output, finishedAt = if (runs) Clock.System.now() else it.finishedAt)
        }
    }

    private suspend fun executeParallelBatch(
        context: AIAgentFunctionalContext,
        batch: List<UIMessagePart.Tool>,
    ) {
        batch.forEach { tool ->
            if (tool.approvalState == ToolApprovalState.Auto ||
                tool.approvalState == ToolApprovalState.Approved
            ) {
                updateTool(tool.toolCallId) {
                    it.copy(startedAt = Clock.System.now(), finishedAt = null)
                }
            }
        }
        val completions = Channel<ToolExecutionCompletion>(Channel.UNLIMITED)
        coroutineScope {
            val jobs = batch.map { tool ->
                launch {
                    completions.send(ToolExecutionCompletion(tool, execute(context, tool)))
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
                completions.cancel()
            }
        }
    }

    private suspend fun updateTool(
        toolCallId: String,
        transform: (UIMessagePart.Tool) -> UIMessagePart.Tool,
    ) {
        val current = checkNotNull(message)
        update(
            current.copy(
                parts = current.parts.map { part ->
                    if (part is UIMessagePart.Tool && part.toolCallId == toolCallId) transform(part) else part
                },
            ),
        )
    }

    private suspend fun execute(
        context: AIAgentFunctionalContext,
        tool: UIMessagePart.Tool,
    ): List<UIMessagePart> = when (val state = tool.approvalState) {
        is ToolApprovalState.Denied -> errorOutput(
            "Tool execution denied by user. Reason: ${state.reason.ifBlank { "No reason provided" }}",
        )
        is ToolApprovalState.Answered -> listOf(UIMessagePart.Text(state.answer))
        ToolApprovalState.Auto, ToolApprovalState.Approved -> runTool(context, tool)
        ToolApprovalState.Pending -> error("Tool ${tool.toolCallId} is still waiting for approval")
    }

    private suspend fun runTool(
        context: AIAgentFunctionalContext,
        tool: UIMessagePart.Tool,
    ): List<UIMessagePart> = try {
        val definition = findTool(tool.toolName)
            ?: return errorOutput("Tool ${tool.toolName} not found.")
        val args = runCatching { json.parseToJsonElement(tool.input.ifBlank { "{}" }) }
            .getOrNull() as? JsonObject
            ?: return errorOutput("Invalid tool arguments JSON for ${tool.toolName}.")
        val timeoutMillis = definition.executionTimeoutMillis ?: request.toolTimeoutMillis
        val result = withTimeoutOrNull(timeoutMillis) {
            context.executeTool(
                MessagePart.Tool.Call(
                    id = tool.toolCallId,
                    tool = tool.toolName,
                    args = args.toString(),
                ),
            )
        } ?: return errorOutput(
            "Tool '${tool.toolName}' timed out after $timeoutMillis ms and was cancelled.",
        )
        result.toUiOutput().ifEmpty { listOf(UIMessagePart.Text(EMPTY_TOOL_OUTPUT)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        errorOutput("Tool execution failed (${e.javaClass.simpleName.ifBlank { "Exception" }}).")
    }

    private fun findTool(name: String): AiTool? = request.tools.find { it.name == name }

    private suspend fun update(updated: UIMessage) {
        message = updated
        events.emit(AgentEvent.MessageUpdated(updated))
    }

    private suspend fun preview(generating: UIMessage) {
        events.emit(AgentEvent.MessageUpdated(generating))
    }

    private suspend fun finish(reason: AgentFinishReason) {
        events.emit(AgentEvent.Finished(checkNotNull(message), reason))
    }
}

private fun ReceivedToolResult.toUiOutput(): List<UIMessagePart> {
    if (resultKind !is ToolResultKind.Success) {
        return errorOutput(output.ifBlank { "Tool execution failed." })
    }
    val contentParts = parts.orEmpty().mapNotNull { part ->
        when (part) {
            is MessagePart.Text -> UIMessagePart.Text(part.text)
            is MessagePart.Attachment -> part.toUiImage()
        }
    }
    return contentParts.ifEmpty { listOf(UIMessagePart.Text(output)) }
}

private fun MessagePart.Attachment.toUiImage(): UIMessagePart? {
    val image = source as? AttachmentSource.Image ?: return null
    val url = when (val content = image.content) {
        is AttachmentContent.URL -> content.url
        is AttachmentContent.Binary.Base64 -> "data:${image.mimeType};base64,${content.base64}"
        is AttachmentContent.Binary.Bytes -> "data:${image.mimeType};base64,${content.asBase64()}"
        is AttachmentContent.PlainText -> return null
    }
    return UIMessagePart.Image(url)
}

private fun UIMessagePart.Tool.toKoogToolResult(): MessagePart.Tool.Result {
    val resultParts = output.mapNotNull { part ->
        when (part) {
            is UIMessagePart.Text -> MessagePart.Text(part.text)
            is UIMessagePart.Image -> part.toKoogAttachmentOrNull()
            else -> null
        }
    }.ifEmpty {
        listOf(
            MessagePart.Text(
                output.joinToString("\n") { (it as? UIMessagePart.Text)?.text.orEmpty() },
            ),
        )
    }
    return MessagePart.Tool.Result(
        id = toolCallId,
        tool = toolName,
        parts = resultParts,
    )
}

private fun UIMessagePart.Image.toKoogAttachmentOrNull(): MessagePart.Attachment? = runCatching {
    val encoded = encodeBase64().getOrThrow()
    val base64 = Regex("^data:[^;,]+;base64,(.*)$", RegexOption.DOT_MATCHES_ALL)
        .matchEntire(encoded.base64)
        ?.groupValues
        ?.get(1)
    val content = when {
        base64 != null -> AttachmentContent.Binary.Base64(base64)
        url.startsWith("http") -> AttachmentContent.URL(url)
        else -> AttachmentContent.Binary.Base64(encoded.base64)
    }
    MessagePart.Attachment(
        AttachmentSource.Image(
            content = content,
            format = encoded.mimeType.substringAfter('/', "jpeg"),
            mimeType = encoded.mimeType,
        ),
    )
}.getOrNull()

private fun errorOutput(error: String): List<UIMessagePart> =
    listOf(UIMessagePart.Text(buildJsonObject { put("error", error) }.toString()))

private fun UIMessage.withStepStats(stepBase: UIMessage, stepTime: Duration): UIMessage = copy(
    usage = stepBase.usage.sum(usage),
    generationTimeMs = (stepBase.generationTimeMs ?: 0L) + stepTime.inWholeMilliseconds,
    lastUsage = usage ?: stepBase.lastUsage,
    stepCount = (stepBase.stepCount ?: 0) + 1,
)

private fun now() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
