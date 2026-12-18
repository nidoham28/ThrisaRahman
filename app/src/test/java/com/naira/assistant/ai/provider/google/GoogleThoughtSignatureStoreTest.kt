package com.naira.assistant.ai.provider.google

import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.ResponseMetaInfo
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.metadataAs
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.core.MessageRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Clock

class GoogleThoughtSignatureStoreTest {
    @Test
    fun `captures Gemini signature from streamed native function call`() {
        val store = GoogleThoughtSignatureStore()

        store.captureResponse(
            Json.parseToJsonElement(
                """{"candidates":[{"content":{"parts":[{"functionCall":{"id":"call-1","name":"lookup","args":{}},"thoughtSignature":"sig-1"}]}}]}""",
            ),
        )

        assertEquals(
            "sig-1",
            store.take("call-1")?.get("thoughtSignature")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun `captures signature from streamed reasoning part`() {
        val store = GoogleThoughtSignatureStore()

        store.captureResponse(
            Json.parseToJsonElement(
                """{"candidates":[{"content":{"parts":[{"text":"reason","thought":true,"thoughtSignature":"sig-1"}]}}]}""",
            ),
        )

        assertEquals(
            "sig-1",
            store.takeReasoningMetadata("sig-1")?.get("thoughtSignature")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun `decodes native function call signature into tool metadata`() {
        val result = GoogleJsonCodec.decodeResponse(
            response = Message.Assistant(
                parts = listOf(
                    MessagePart.Reasoning(content = emptyList(), encrypted = "sig-1"),
                    MessagePart.Tool.Call(
                        id = "call-1",
                        tool = "lookup",
                        args = """{"query":"weather"}""",
                    ),
                ),
                metaInfo = ResponseMetaInfo(Clock.System.now()),
            ),
            fallbackModelId = "gemini-3.1-flash-lite",
        )

        val toolCall = result.message.parts.single() as UIMessagePart.Tool
        assertEquals(
            "sig-1",
            toolCall.metadataAs<GoogleThoughtMetadata>()?.thoughtSignature,
        )
    }

    @Test
    fun `visible thought signature survives decode and prompt encoding`() {
        val result = GoogleJsonCodec.decodeResponse(
            response = Message.Assistant(
                parts = listOf(
                    MessagePart.Reasoning(content = listOf("reason"), encrypted = "sig-1"),
                ),
                metaInfo = ResponseMetaInfo(Clock.System.now()),
            ),
            fallbackModelId = "gemini-3.1-flash-lite",
        )
        val reasoning = result.message.parts.single() as UIMessagePart.Reasoning

        assertEquals("sig-1", reasoning.metadataAs<GoogleThoughtMetadata>()?.thoughtSignature)

        val prompt = GoogleJsonCodec.encodePrompt(
            messages = listOf(
                UIMessage(role = MessageRole.ASSISTANT, parts = listOf(reasoning)),
            ),
            params = AssistantGenerationParams(model = Model(modelId = "gemini-3.1-flash-lite")),
        )
        val encoded = (prompt.messages.single() as Message.Assistant).parts.single() as MessagePart.Reasoning

        assertEquals("sig-1", encoded.encrypted)
    }
}
