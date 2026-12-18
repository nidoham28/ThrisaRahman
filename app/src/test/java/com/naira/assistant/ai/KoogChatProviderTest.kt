package com.naira.assistant.ai

import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.llm.LLMCapability
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KoogChatProviderTest {
    @Test
    fun `custom OpenAI-compatible model declares chat completions capability`() {
        val model = Model(modelId = "gemini-3.5-flash-lite").toKoogModel()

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
        ).toKoogParams()

        assertEquals(900, params.maxTokens)
        assertEquals(0.6f.toDouble(), params.temperature)
        assertEquals(
            0.8,
            params.additionalProperties?.get("top_p")?.let { (it as JsonPrimitive).content.toDouble() },
        )
        assertTrue(params.additionalProperties?.containsKey("repetition_penalty") == true)
        assertTrue(params.additionalProperties?.containsKey("seed") == true)
    }
}
