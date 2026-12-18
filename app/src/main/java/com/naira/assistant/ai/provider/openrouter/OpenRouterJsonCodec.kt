package com.naira.assistant.ai.provider.openrouter

import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.clients.openrouter.OpenRouterClientSettings
import ai.koog.prompt.executor.clients.openrouter.OpenRouterLLMClient
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.provider.ProviderJsonCodec
import com.naira.assistant.ai.provider.chatgpt.ChatGptJsonCodec
import com.naira.assistant.ai.provider.chatgpt.toKoogModel

/** OpenRouter uses ChatGPT's Chat Completions JSON format; auth normalization stays provider-specific. */
internal object OpenRouterJsonCodec : ProviderJsonCodec by ChatGptJsonCodec {
    override fun createClient(apiKey: String, baseUrl: String): LLMClient = OpenRouterLLMClient(
        apiKey = apiKey,
        settings = OpenRouterClientSettings(
            baseUrl = baseUrl,
            chatCompletionsPath = "chat/completions",
        ),
        httpClientFactory = createHttpClientFactory(),
    )

    override fun encodePrompt(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Prompt {
        require(messages.none { message ->
            message.parts.filterIsInstance<UIMessagePart.Tool>().any { it.toolName.isBlank() }
        }) {
            "This conversation contains an incomplete tool call with no function name. Start a new conversation to continue."
        }
        return ChatGptJsonCodec.encodePrompt(messages, params)
    }

    override fun encodeModel(model: Model): LLModel =
        model.toKoogModel().copy(provider = LLMProvider.OpenRouter)
}
