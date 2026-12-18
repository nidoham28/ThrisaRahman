package com.naira.assistant.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Test

class KoogSpecialistRunnerTest {
    @Test
    fun `Koog specialist keeps the selected provider prompt and output budget`() = runBlocking {
        val provider = RecordingProvider()

        val result = runKoogSpecialist(
            provider = provider,
            providerSetting = ProviderSetting.Google(apiKey = "test-key"),
            model = Model(modelId = "test-model"),
            reasoningLevel = ReasoningLevel.OFF,
            systemPrompt = "Specialist rules",
            taskPrompt = "Analyze this request",
            maxOutputTokens = 800,
        )

        assertEquals("Specialist result", result)
        assertEquals(
            listOf(
                MessageRole.SYSTEM to "Specialist rules",
                MessageRole.USER to "Analyze this request",
            ),
            provider.calls.single().messages.map { message ->
                message.role to message.parts.filterIsInstance<UIMessagePart.Text>().single().text
            },
        )
        assertEquals("test-model", provider.calls.single().params.model.modelId)
        assertEquals(800, provider.calls.single().params.maxTokens)
    }

    private class RecordingProvider : Provider<ProviderSetting.Google> {
        data class Call(
            val messages: List<UIMessage>,
            val params: TextGenerationParams,
        )

        val calls = mutableListOf<Call>()

        override suspend fun listModels(providerSetting: ProviderSetting.Google) = emptyList<Model>()

        override suspend fun generateText(
            providerSetting: ProviderSetting.Google,
            messages: List<UIMessage>,
            params: TextGenerationParams,
        ): TextGenerationResult {
            calls += Call(messages, params)
            return TextGenerationResult(
                id = "response",
                model = params.model.modelId,
                message = UIMessage.assistant("Specialist result"),
            )
        }

        override suspend fun streamText(
            providerSetting: ProviderSetting.Google,
            messages: List<UIMessage>,
            params: TextGenerationParams,
        ): Flow<StreamChunk> = emptyFlow()
    }
}
