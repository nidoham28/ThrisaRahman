package com.naira.assistant.ai

import ai.koog.agents.core.agent.AIAgent
import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.prompt.Prompt
import ai.koog.prompt.dsl.ModerationResult
import ai.koog.prompt.executor.model.PromptExecutor
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.streaming.StreamFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import me.rerere.ai.agent.RetryPolicy
import me.rerere.ai.agent.withRetry
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

internal suspend fun <T : ProviderSetting> runKoogSpecialist(
    provider: Provider<T>,
    providerSetting: T,
    model: Model,
    reasoningLevel: ReasoningLevel,
    systemPrompt: String,
    taskPrompt: String,
    maxOutputTokens: Int,
): String {
    val executor = ProviderBackedKoogExecutor(
        provider = provider,
        providerSetting = providerSetting,
        model = model,
        reasoningLevel = reasoningLevel,
        maxOutputTokens = maxOutputTokens,
    )
    val koogProvider = when (providerSetting) {
        is ProviderSetting.Google -> LLMProvider.Google
        is ProviderSetting.OpenAI -> LLMProvider.OpenAI
        else -> error("Koog specialists support only Google and OpenAI-compatible providers.")
    }
    val agent = AIAgent(
        promptExecutor = executor,
        systemPrompt = systemPrompt,
        llmModel = LLModel(
            provider = koogProvider,
            id = model.modelId,
            capabilities = listOf(LLMCapability.Temperature),
            contextLength = model.contextLength.toLong(),
        ),
    )
    return try {
        agent.run(taskPrompt)
    } finally {
        agent.close()
    }
}

private class ProviderBackedKoogExecutor<T : ProviderSetting>(
    private val provider: Provider<T>,
    private val providerSetting: T,
    private val model: Model,
    private val reasoningLevel: ReasoningLevel,
    private val maxOutputTokens: Int,
) : PromptExecutor() {
    override suspend fun execute(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Message.Assistant {
        require(tools.isEmpty()) { "Specialist agents do not support tools." }
        require(model.id == this.model.modelId) { "Unexpected model requested by Koog." }

        val result = withRetry(RetryPolicy.NETWORK) {
            provider.generateText(
                providerSetting = providerSetting,
                messages = prompt.messages.map(Message::toProviderMessage),
                params = AssistantSampling.params(
                    model = this.model,
                    reasoningLevel = reasoningLevel,
                    answerTokens = maxOutputTokens,
                ),
            )
        }
        val parts = result.message.parts
            .filterIsInstance<UIMessagePart.Text>()
            .map { MessagePart.Text(it.text) }
        return Message.Assistant(
            parts = parts,
            metaInfo = ResponseMetaInfo.Empty,
            finishReason = result.finishReason,
        )
    }

    override fun executeStreaming(
        prompt: Prompt,
        model: LLModel,
        tools: List<ToolDescriptor>,
    ): Flow<StreamFrame> = flow {
        val response = execute(prompt, model, tools)
        response.parts.filterIsInstance<MessagePart.Text>().forEach {
            emit(StreamFrame.TextComplete(it.text))
        }
        emit(StreamFrame.End(metaInfo = response.metaInfo))
    }

    override suspend fun moderate(prompt: Prompt, model: LLModel): ModerationResult {
        throw UnsupportedOperationException("Provider-backed specialist agents do not support moderation.")
    }

    override fun close() = Unit
}

private fun Message.toProviderMessage(): UIMessage {
    val text = parts.joinToString("\n") { part ->
        (part as? MessagePart.Text)?.text
            ?: error("Specialist agents only accept text prompt parts.")
    }
    return when (this) {
        is Message.System -> UIMessage.system(text)
        is Message.User -> UIMessage.user(text)
        is Message.Assistant -> UIMessage.assistant(text)
    }
}
