package com.naira.assistant.ai.koog

import ai.koog.prompt.Prompt
import com.naira.assistant.ai.AssistantSampling
import com.naira.assistant.domain.settings.AssistantProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class KoogSpecialistRunnerTest {
    @Test
    fun `Gemini specialist uses native Google API endpoint`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.GEMINI,
            apiKey = "test-key",
        )

        assertEquals("https://generativelanguage.googleapis.com", setting.baseUrl)
        assertEquals(AssistantProvider.GEMINI, setting.provider)
    }

    @Test
    fun `OpenAI-compatible specialist keeps its configured endpoint`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.CUSTOM,
            apiKey = "test-key",
            providerBaseUrl = "https://example.test/v1",
        )

        assertEquals("https://example.test/v1", setting.baseUrl)
    }

    @Test
    fun `Koog specialist prompt applies the requested output budget`() {
        val prompt = Prompt(messages = emptyList(), id = "test")

        val bounded = prompt.withOutputBudget(maxOutputTokens = 800)

        assertEquals(800, bounded.params.maxTokens)
        assertEquals(AssistantSampling.TEMPERATURE.toDouble(), bounded.params.temperature)
        assertEquals(prompt.messages, bounded.messages)
    }
}
