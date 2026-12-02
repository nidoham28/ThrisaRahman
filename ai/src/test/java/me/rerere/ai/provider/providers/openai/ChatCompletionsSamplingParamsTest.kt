package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.util.KeyRoulette
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/**
 * Sampling parameters are only valid on some OpenAI-compatible endpoints:
 * - `frequency_penalty`, `presence_penalty` and `seed` are part of the OpenAI schema
 * - `top_k` and `repetition_penalty` are OpenRouter extensions
 * - models that reject temperature-family sampling must not receive any of them
 */
class ChatCompletionsSamplingParamsTest {

    private lateinit var api: ChatCompletionsAPI

    @Before
    fun setUp() {
        api = ChatCompletionsAPI(OkHttpClient(), KeyRoulette.default())
    }

    @Test
    fun `openrouter receives the whole sampling profile`() {
        val body = buildRequest(
            modelId = "openrouter/auto",
            baseUrl = "https://openrouter.ai/api/v1",
        )

        assertEquals(0.8f, body["temperature"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(0.9f, body["top_p"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(40, body["top_k"]!!.jsonPrimitive.int)
        assertEquals(0.2f, body["frequency_penalty"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(0.1f, body["presence_penalty"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(1.05f, body["repetition_penalty"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(42, body["seed"]!!.jsonPrimitive.int)
        assertEquals(1_500, body["max_tokens"]!!.jsonPrimitive.int)
    }

    @Test
    fun `plain openai compatible endpoint omits the openrouter only extensions`() {
        val body = buildRequest(
            modelId = "deepseek-v4.1-flash-1017",
            baseUrl = "https://tokens.bd/v1",
        )

        assertEquals(0.8f, body["temperature"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(0.2f, body["frequency_penalty"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(0.1f, body["presence_penalty"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(42, body["seed"]!!.jsonPrimitive.int)
        assertFalse(body.containsKey("top_k"))
        assertFalse(body.containsKey("repetition_penalty"))
    }

    @Test
    fun `models that reject sampling params receive none of them`() {
        val body = buildRequest(modelId = "o3", baseUrl = "https://api.openai.com/v1")

        assertFalse(body.containsKey("temperature"))
        assertFalse(body.containsKey("top_p"))
        assertFalse(body.containsKey("top_k"))
        assertFalse(body.containsKey("frequency_penalty"))
        assertFalse(body.containsKey("presence_penalty"))
        assertFalse(body.containsKey("repetition_penalty"))
        assertFalse(body.containsKey("seed"))
        // The output budget is independent from the sampling family and is still sent
        assertEquals(1_500, body["max_tokens"]!!.jsonPrimitive.int)
    }

    @Test
    fun `unset sampling params are not sent`() {
        val method = ChatCompletionsAPI::class.java.getDeclaredMethod(
            "buildChatCompletionRequest",
            List::class.java,
            TextGenerationParams::class.java,
            ProviderSetting.OpenAI::class.java,
            Boolean::class.javaPrimitiveType,
        )
        method.isAccessible = true
        val body = method.invoke(
            api,
            listOf(UIMessage.user("hi")),
            TextGenerationParams(model = Model(modelId = "openrouter/auto")),
            ProviderSetting.OpenAI(baseUrl = "https://openrouter.ai/api/v1"),
            false,
        ) as JsonObject

        listOf(
            "temperature",
            "top_p",
            "top_k",
            "frequency_penalty",
            "presence_penalty",
            "repetition_penalty",
            "seed",
            "max_tokens",
        ).forEach { key -> assertFalse("$key must not be sent when unset", body.containsKey(key)) }
    }

    private fun buildRequest(modelId: String, baseUrl: String): JsonObject {
        val method = ChatCompletionsAPI::class.java.getDeclaredMethod(
            "buildChatCompletionRequest",
            List::class.java,
            TextGenerationParams::class.java,
            ProviderSetting.OpenAI::class.java,
            Boolean::class.javaPrimitiveType,
        )
        method.isAccessible = true
        return method.invoke(
            api,
            listOf(UIMessage.user("hi")),
            TextGenerationParams(
                model = Model(modelId = modelId, abilities = listOf(ModelAbility.TOOL)),
                temperature = 0.8f,
                topP = 0.9f,
                topK = 40,
                maxTokens = 1_500,
                frequencyPenalty = 0.2f,
                presencePenalty = 0.1f,
                repetitionPenalty = 1.05f,
                seed = 42,
            ),
            ProviderSetting.OpenAI(baseUrl = baseUrl),
            true,
        ) as JsonObject
    }
}
