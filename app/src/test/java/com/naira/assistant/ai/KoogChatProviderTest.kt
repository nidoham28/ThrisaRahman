package com.naira.assistant.ai

import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.executor.clients.google.GoogleLLMClient
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openrouter.OpenRouterLLMClient
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.ai.provider.chatgpt.ChatGptJsonCodec
import com.naira.assistant.ai.provider.chatgpt.toKoogMessages
import com.naira.assistant.ai.provider.chatgpt.toKoogModel
import com.naira.assistant.ai.provider.chatgpt.toKoogParams
import com.naira.assistant.ai.provider.google.GoogleJsonCodec
import com.naira.assistant.ai.provider.jsonCodec
import com.naira.assistant.domain.settings.AssistantProviderApiType
import com.naira.assistant.domain.settings.AssistantProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock

class KoogChatProviderTest {
    @Test
    fun `custom OpenAI-compatible model declares chat completions capability`() {
        val model = Model(modelId = "gemini-3.1-flash-lite").toKoogModel()

        assertTrue(model.capabilities?.contains(LLMCapability.Completion) == true)
        assertTrue(model.capabilities?.contains(LLMCapability.OpenAIEndpoint.Completions) == true)
    }

    @Test
    fun `user text and inline image become Koog request content`() {
        val message = UIMessage(
            role = MessageRole.USER,
            parts = listOf(
                UIMessagePart.Text("Describe this"),
                UIMessagePart.Image("data:image/png;base64,AA=="),
            ),
        )

        val koog = message.toKoogMessages().single() as Message.User

        assertEquals("Describe this", (koog.parts[0] as MessagePart.Text).text)
        val image = koog.parts[1] as MessagePart.Attachment
        val source = image.source as AttachmentSource.Image
        assertEquals("image/png", source.mimeType)
        assertEquals("AA==", (source.content as AttachmentContent.Binary.Base64).base64)
    }

    @Test
    fun `assistant tool call and result are restored in Koog message history`() {
        val message = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Tool(
                    toolCallId = "call-1",
                    toolName = "lookup",
                    input = """{"query":"weather"}""",
                    output = listOf(UIMessagePart.Text("sunny")),
                ),
            ),
        )

        val koog = message.toKoogMessages()

        assertEquals(2, koog.size)
        val call = (koog[0] as Message.Assistant).parts.single() as MessagePart.Tool.Call
        assertEquals("call-1", call.id)
        assertEquals("lookup", call.tool)
        val result = (koog[1] as Message.User).parts.single() as MessagePart.Tool.Result
        assertEquals("sunny", result.output)
    }

    @Test
    fun `ChatGPT JSON codec decodes provider output`() {
        val result = ChatGptJsonCodec.decodeResponse(
            response = Message.Assistant(
                parts = listOf(MessagePart.Text("hello")),
                metaInfo = ResponseMetaInfo(Clock.System.now()),
            ),
            fallbackModelId = "test-model",
        )

        assertEquals("test-model", result.model)
        assertEquals("hello", (result.message.parts.single() as UIMessagePart.Text).text)
    }

    @Test
    fun `generation sampling parameters retain token and penalty settings`() {
        val params = AssistantGenerationParams(
            model = Model(modelId = "model"),
            temperature = 0.6f,
            topP = 0.8f,
            topK = 20,
            maxTokens = 900,
            frequencyPenalty = 0.2f,
            presencePenalty = 0.1f,
            repetitionPenalty = 1.05f,
            seed = 41,
        ).toKoogParams(AssistantProviderApiType.OPENAI_COMPATIBLE)

        assertEquals(900, params.maxTokens)
        assertEquals(0.6f.toDouble(), params.temperature)
        assertEquals(
            0.8,
            params.additionalProperties?.get("top_p")?.let { (it as JsonPrimitive).content.toDouble() },
        )
        assertTrue(params.additionalProperties?.containsKey("presence_penalty") == true)
        assertTrue(params.additionalProperties?.containsKey("repetition_penalty") == true)
        assertTrue(params.additionalProperties?.containsKey("seed") == true)
    }

    @Test
    fun `Gemini sampling parameters omit unsupported OpenAI fields`() {
        val params = AssistantGenerationParams(
            model = Model(modelId = "gemini-3.1-flash-lite"),
            temperature = 0.6f,
            topP = 0.8f,
            topK = 20,
            maxTokens = 900,
            frequencyPenalty = 0.2f,
            presencePenalty = 0.1f,
            repetitionPenalty = 1.05f,
            seed = 41,
        ).toKoogParams(AssistantProviderApiType.GEMINI)

        assertEquals(900, params.maxTokens)
        assertEquals(0.6f.toDouble(), params.temperature)
        assertEquals(0.8, params.additionalProperties?.get("top_p")?.let { (it as JsonPrimitive).content.toDouble() })
        assertTrue(params.additionalProperties?.containsKey("seed") == true)
        assertFalse(params.additionalProperties?.containsKey("top_k") == true)
        assertFalse(params.additionalProperties?.containsKey("frequency_penalty") == true)
        assertFalse(params.additionalProperties?.containsKey("presence_penalty") == true)
        assertFalse(params.additionalProperties?.containsKey("repetition_penalty") == true)
    }

    @Test
    fun `providers select native or OpenAI compatible Koog clients`() {
        val gemini = AssistantProvider.GEMINI.jsonCodec()
        val openRouter = AssistantProvider.OPENROUTER.jsonCodec()
        val tokensBd = AssistantProvider.TOKENS_BD.jsonCodec()
        val custom = AssistantProvider.CUSTOM.jsonCodec()

        val clients = listOf(
            gemini.createClient("key", "https://generativelanguage.googleapis.com"),
            openRouter.createClient("key", "https://openrouter.ai/api/v1"),
            tokensBd.createClient("key", "https://tokens.bd/v1"),
            custom.createClient("key", "https://example.test/v1"),
        )
        try {
            assertTrue(clients[0] is GoogleLLMClient)
            assertTrue(clients[1] is OpenRouterLLMClient)
            assertTrue(clients[2] is OpenAILLMClient)
            assertTrue(clients[3] is OpenAILLMClient)

            assertEquals(
                LLMProvider.Google,
                gemini.encodeModel(Model(modelId = "gemini-3.1-flash-lite")).provider,
            )
            assertEquals(
                LLMProvider.OpenRouter,
                openRouter.encodeModel(Model(modelId = "openrouter/auto")).provider,
            )
        } finally {
            clients.forEach { it.close() }
        }
    }

    @Test
    fun `Gemini prompt restores thought signature before the matching tool call`() {
        val prompt = GoogleJsonCodec.encodePrompt(
            messages = listOf(
                UIMessage(
                    role = MessageRole.ASSISTANT,
                    parts = listOf(
                        UIMessagePart.Tool(
                            toolCallId = "call-1",
                            toolName = "lookup",
                            input = """{"query":"weather"}""",
                            metadata = com.naira.assistant.ai.chat.GoogleThoughtMetadata("sig-1")
                                .toMetadata(),
                        ),
                    ),
                ),
            ),
            params = AssistantGenerationParams(model = Model(modelId = "gemini-3.1-flash-lite")),
        )

        val parts = (prompt.messages.single() as Message.Assistant).parts
        val signature = parts.first() as MessagePart.Reasoning
        val call = parts.last() as MessagePart.Tool.Call
        assertEquals("sig-1", signature.encrypted)
        assertEquals("call-1", call.id)
    }
}
