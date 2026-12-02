package me.rerere.ai.provider.providers.claude

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Anthropic accepts `top_k` only alongside a fixed temperature and silently drops sampling settings
 * while thinking is enabled, so `top_k` follows exactly the same gate as `temperature`.
 */
class ClaudeSamplingParamsTest {
    private val provider = ClaudeProvider(OkHttpClient())

    @Test
    fun `top_k is sent when thinking is off`() {
        val body = buildRequest(
            params = TextGenerationParams(
                model = Model(modelId = "claude-sonnet-4-6", abilities = listOf(ModelAbility.REASONING)),
                temperature = 0.8f,
                topP = 0.9f,
                topK = 40,
                maxTokens = 1_500,
                reasoningLevel = ReasoningLevel.OFF,
            ),
        )

        assertEquals(40, body["top_k"]!!.jsonPrimitive.int)
        assertEquals(1_500, body["max_tokens"]!!.jsonPrimitive.int)
    }

    @Test
    fun `top_k is omitted when thinking is enabled`() {
        val body = buildRequest(
            params = TextGenerationParams(
                model = Model(modelId = "claude-sonnet-4-6", abilities = listOf(ModelAbility.REASONING)),
                temperature = 0.8f,
                topK = 40,
                maxTokens = 1_500,
                reasoningLevel = ReasoningLevel.HIGH,
            ),
        )

        assertFalse(body.containsKey("top_k"))
        assertFalse(body.containsKey("temperature"))
    }

    private fun buildRequest(params: TextGenerationParams): JsonObject {
        val method = ClaudeProvider::class.java.getDeclaredMethod(
            "buildMessageRequest",
            ProviderSetting.Claude::class.java,
            List::class.java,
            TextGenerationParams::class.java,
            Boolean::class.javaPrimitiveType,
        )
        method.isAccessible = true
        return method.invoke(
            provider,
            ProviderSetting.Claude(),
            listOf(UIMessage.user("hi")),
            params,
            false,
        ) as JsonObject
    }
}
