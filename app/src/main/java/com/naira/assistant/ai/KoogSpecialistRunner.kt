package com.naira.assistant.ai

import ai.koog.agents.core.agent.AIAgent
import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.prompt.Prompt
import ai.koog.prompt.dsl.ModerationResult
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.model.PromptExecutor
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import ai.koog.prompt.params.LLMParams
import ai.koog.prompt.streaming.StreamFrame
import kotlinx.coroutines.flow.Flow
import com.naira.assistant.ai.agent.RetryPolicy
import com.naira.assistant.ai.agent.withRetry
import com.naira.assistant.ai.provider.jsonCodec
import com.naira.assistant.ai.model.Model
import com.naira.assistant.domain.settings.AssistantProvider

internal suspend fun runKoogSpecialist(
    provider: AssistantProvider,
    apiKey: String,
    baseUrl: String,
    modelId: String,
    systemPrompt: String,
    taskPrompt: String,
    maxOutputTokens: Int,
): String {
    require(apiKey.isNotBlank()) { "${provider.displayName} API key must not be blank" }
    require(modelId.isNotBlank()) { "Model id must not be blank" }
    require(maxOutputTokens > 0) { "Maximum output tokens must be positive." }

    val codec = provider.jsonCodec()
    val client = codec.createClient(apiKey, baseUrl.trimEnd('/'))
    val executor = KoogClientPromptExecutor(client, maxOutputTokens)
    val agent = AIAgent(
        promptExecutor = executor,
        systemPrompt = systemPrompt,
        llmModel = codec.encodeModel(createAssistantModel(modelId)),
    )
    return try {
        withRetry(RetryPolicy.NETWORK) {
            agent.run(taskPrompt)
        }
    } finally {
        agent.close()
    }
}

private class KoogClientPromptExecutor(
    private val client: LLMClient,
    private val maxOutputTokens: Int,
) : PromptExecutor() {
    override suspend fun execute(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Message.Assistant = client.execute(
        prompt.withOutputBudget(maxOutputTokens),
        model,
        tools,
    )

    override fun executeStreaming(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Flow<StreamFrame> = client.executeStreaming(
        prompt.withOutputBudget(maxOutputTokens),
        model,
        tools,
    )

    override suspend fun moderate(prompt: Prompt, model: LLModel): ModerationResult {
        throw UnsupportedOperationException("Specialist agents do not support moderation.")
    }

    override fun close() {
        client.close()
    }
}

internal fun Prompt.withOutputBudget(maxOutputTokens: Int): Prompt =
    copy(
        params = params.copy(
            temperature = AssistantSampling.TEMPERATURE.toDouble(),
            maxTokens = maxOutputTokens,
            additionalProperties = mapOf(
                "top_p" to kotlinx.serialization.json.JsonPrimitive(AssistantSampling.TOP_P),
            ),
        ),
    )
