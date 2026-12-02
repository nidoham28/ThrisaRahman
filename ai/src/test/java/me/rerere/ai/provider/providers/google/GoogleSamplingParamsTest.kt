package me.rerere.ai.provider.providers.google

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * `generationConfig` must carry the sampling profile under Gemini's own field names:
 * `topK`, `topP`, `temperature`, `maxOutputTokens`, `seed`.
 *
 * `presencePenalty` / `frequencyPenalty` are intentionally never sent: current Gemini thinking
 * models reject them with a 400 instead of ignoring them.
 */
class GoogleSamplingParamsTest {
    private val provider = GoogleProvider(OkHttpClient())

    @Test
    fun `generation config carries the sampling profile`() {
        val config = generationConfig(
            params = TextGenerationParams(
                model = Model(modelId = "gemini-2.5-flash"),
                temperature = 0.8f,
                topP = 0.9f,
                topK = 40,
                maxTokens = 1_500,
                frequencyPenalty = 0.2f,
                presencePenalty = 0.1f,
                seed = 7,
            ),
        )

        assertEquals(0.8f, config["temperature"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(0.9f, config["topP"]!!.jsonPrimitive.float, 0.0001f)
        assertEquals(40, config["topK"]!!.jsonPrimitive.int)
        assertEquals(1_500, config["maxOutputTokens"]!!.jsonPrimitive.int)
        assertEquals(7, config["seed"]!!.jsonPrimitive.int)
        // A rejected field fails the whole request, so penalties must never appear here
        assertFalse(config.containsKey("frequencyPenalty"))
        assertFalse(config.containsKey("presencePenalty"))
    }

    @Test
    fun `unset sampling params keep the model defaults`() {
        val config = generationConfig(
            params = TextGenerationParams(model = Model(modelId = "gemini-2.5-flash")),
        )

        // topK is sent because the profile always sets it; only the unset fields are omitted
        listOf(
            "temperature",
            "topP",
            "maxOutputTokens",
            "frequencyPenalty",
            "presencePenalty",
            "seed",
        ).forEach { key -> assertFalse("$key must not be sent when unset", config.containsKey(key)) }
    }

    private fun generationConfig(params: TextGenerationParams): JsonObject {
        val method = GoogleProvider::class.java.getDeclaredMethod(
            "buildCompletionRequestBody",
            List::class.java,
            TextGenerationParams::class.java,
        )
        method.isAccessible = true
        val body = method.invoke(provider, listOf(UIMessage.user("hi")), params) as JsonObject
        return body["generationConfig"]!!.jsonObject
    }
}
