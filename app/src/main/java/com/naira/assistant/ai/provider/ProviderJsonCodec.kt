package com.naira.assistant.ai.provider

import ai.koog.http.client.KoogHttpClient
import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.AssistantGenerationResult
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.provider.google.GoogleJsonCodec
import com.naira.assistant.ai.provider.openai_compatible.OpenAICompatibleJsonCodec
import com.naira.assistant.ai.provider.openrouter.OpenRouterJsonCodec
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.serialization.json.JsonObject

internal interface ProviderJsonCodec {
    val apiType: AssistantProviderApiType

    fun createClient(apiKey: String, baseUrl: String): LLMClient

    fun createHttpClientFactory(): KoogHttpClient.Factory

    fun encodePrompt(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Prompt

    fun encodeModel(model: Model): LLModel

    fun decodeResponse(
        response: Message.Assistant,
        fallbackModelId: String,
    ): AssistantGenerationResult

    fun takeToolCallMetadata(toolCallId: String): JsonObject? = null

    fun takeReasoningMetadata(reasoningId: String): JsonObject? = null
}

internal fun AssistantProvider.jsonCodec(): ProviderJsonCodec = when (this) {
    AssistantProvider.GEMINI -> GoogleJsonCodec
    AssistantProvider.OPENROUTER -> OpenRouterJsonCodec
    AssistantProvider.TOKENS_BD,
    AssistantProvider.CUSTOM,
    -> OpenAICompatibleJsonCodec
}
