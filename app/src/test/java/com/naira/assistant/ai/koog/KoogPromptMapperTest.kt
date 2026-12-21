package com.naira.assistant.ai.koog

import ai.koog.prompt.executor.clients.google.GoogleLLMClient
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openrouter.OpenRouterLLMClient
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.streaming.StreamFrame
import ai.koog.prompt.streaming.buildStreamFrameFlow
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.metadataAs
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.model.Model
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock

class KoogPromptMapperTest {
    @Test
    fun `custom OpenAI-compatible model declares chat completions capability`() {
        val model = Model(modelId = "gemini-3.1-flash-lite").toKoogModel(
            apiType = AssistantProviderApiType.OPENAI_COMPATIBLE,
            provider = AssistantProvider.CUSTOM,
        )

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

        val koog = message.toKoogMessages(AssistantProviderApiType.OPENAI_COMPATIBLE).single() as Message.User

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

        val koog = message.toKoogMessages(AssistantProviderApiType.OPENAI_COMPATIBLE)

        assertEquals(2, koog.size)
        val call = (koog[0] as Message.Assistant).parts.single() as MessagePart.Tool.Call
        assertEquals("call-1", call.id)
        assertEquals("lookup", call.tool)
        val result = (koog[1] as Message.User).parts.single() as MessagePart.Tool.Result
        assertEquals("sunny", result.output)
    }

    @Test
    fun `Koog response decodes provider output`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.CUSTOM,
            apiKey = "key",
            providerBaseUrl = "https://example.test/v1",
        )
        val result = Message.Assistant(
            parts = listOf(MessagePart.Text("hello")),
            metaInfo = ResponseMetaInfo(Clock.System.now()),
        ).toGenerationResult(setting, fallbackModelId = "test-model")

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
        val geminiSetting = createAssistantProviderSetting(AssistantProvider.GEMINI, "key")
        val openRouterSetting = createAssistantProviderSetting(AssistantProvider.OPENROUTER, "key")
        val tokensBdSetting = createAssistantProviderSetting(AssistantProvider.TOKENS_BD, "key")
        val customSetting = createAssistantProviderSetting(
            AssistantProvider.CUSTOM,
            "key",
            "https://example.test/v1",
        )

        val clients = listOf(
            createKoogClient(geminiSetting),
            createKoogClient(openRouterSetting),
            createKoogClient(tokensBdSetting),
            createKoogClient(customSetting),
        )
        try {
            assertTrue(clients[0] is GoogleLLMClient)
            assertTrue(clients[1] is OpenRouterLLMClient)
            assertTrue(clients[2] is OpenAILLMClient)
            assertTrue(clients[3] is OpenAILLMClient)

            assertEquals(
                LLMProvider.Google,
                Model(modelId = "gemini-3.1-flash-lite").toKoogModel(geminiSetting).provider,
            )
            assertEquals(
                LLMProvider.OpenRouter,
                Model(modelId = "openrouter/auto").toKoogModel(openRouterSetting).provider,
            )
        } finally {
            clients.forEach { it.close() }
        }
    }

    @Test
    fun `tool call fragments survive an intermediate completion when the id arrives late`() = runBlocking {
        val frames = buildStreamFrameFlow {
            emitToolCallDelta(id = null, name = null, args = "{", index = 1)
            emitToolCallDelta(
                id = "call-1",
                name = "device_management",
                args = """"action":"battery"}""",
                index = 1,
            )
            emitEnd()
        }.toList()
        val assembler = KoogStreamToolCallAssembler()

        frames.forEach { frame ->
            when (frame) {
                is StreamFrame.ToolCallDelta -> assembler.add(frame)
                is StreamFrame.ToolCallComplete -> assembler.complete(frame)
                else -> Unit
            }
        }

        val calls = assembler.finish()
        assertEquals(1, calls.size)
        assertEquals("call-1", calls.single().id)
        assertEquals("device_management", calls.single().name)
        assertEquals("""{"action":"battery"}""", calls.single().arguments)
    }

    @Test
    fun `Gemini calls with the same index and no ids keep separate names and arguments`() = runBlocking {
        val frames = buildStreamFrameFlow {
            emitToolCallDelta(
                id = null,
                name = "get_current_time",
                args = """{"action":"get_current_time"}""",
                index = 0,
            )
            emitToolCallDelta(
                id = null,
                name = "get_device_info",
                args = """{"action":"get_device_info","category":"battery"}""",
                index = 0,
            )
            emitToolCallDelta(
                id = null,
                name = "get_location",
                args = """{"location":"Dhaka"}""",
                index = 0,
            )
            emitEnd()
        }.toList()
        val assembler = KoogStreamToolCallAssembler(
            separateCallsOnNameChange = true,
            argumentsAreSnapshots = true,
        )

        frames.forEach { frame ->
            when (frame) {
                is StreamFrame.ToolCallDelta -> assembler.add(frame)
                is StreamFrame.ToolCallComplete -> assembler.complete(frame)
                else -> Unit
            }
        }

        assertEquals(
            listOf(
                Triple("tool-0", "get_current_time", """{"action":"get_current_time"}"""),
                Triple("tool-0-1", "get_device_info", """{"action":"get_device_info","category":"battery"}"""),
                Triple("tool-0-2", "get_location", """{"location":"Dhaka"}"""),
            ),
            assembler.finish().map { Triple(it.id, it.name, it.arguments) },
        )
    }

    @Test
    fun `tool calls with different ids and the same index are not merged`() = runBlocking {
        val frames = buildStreamFrameFlow {
            emitToolCallDelta(id = "call-1", name = "lookup", args = """{"query":"time"}""", index = 0)
            emitToolCallDelta(id = "call-2", name = "lookup", args = """{"query":"battery"}""", index = 0)
            emitEnd()
        }.toList()
        val assembler = KoogStreamToolCallAssembler()

        frames.forEach { frame ->
            when (frame) {
                is StreamFrame.ToolCallDelta -> assembler.add(frame)
                is StreamFrame.ToolCallComplete -> assembler.complete(frame)
                else -> Unit
            }
        }

        assertEquals(
            listOf(
                "call-1" to """{"query":"time"}""",
                "call-2" to """{"query":"battery"}""",
            ),
            assembler.finish().map { it.id to it.arguments },
        )
    }

    @Test
    fun `tool call without a function name fails locally`() {
        val assembler = KoogStreamToolCallAssembler()
        assembler.add(StreamFrame.ToolCallDelta(id = "call-1", name = null, content = "{}", index = 0))

        val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            assembler.finish()
        }

        assertTrue(error.message.orEmpty().contains("without a function name"))
    }

    @Test
    fun `OpenRouter rejects saved tool calls without a name before sending a request`() {
        val setting = createAssistantProviderSetting(AssistantProvider.OPENROUTER, "key")
        val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            encodeKoogPrompt(
                messages = listOf(
                    UIMessage(
                        role = MessageRole.ASSISTANT,
                        parts = listOf(
                            UIMessagePart.Tool(
                                toolCallId = "call-1",
                                toolName = "",
                                input = "{}",
                            ),
                        ),
                    ),
                ),
                params = AssistantGenerationParams(model = Model(modelId = "openrouter/auto")),
                setting = setting,
            )
        }

        assertTrue(error.message.orEmpty().contains("incomplete tool call"))
    }

    @Test
    fun `Gemini prompt restores thought signature before the matching tool call`() {
        val setting = createAssistantProviderSetting(AssistantProvider.GEMINI, "key")
        val prompt = encodeKoogPrompt(
            messages = listOf(
                UIMessage(
                    role = MessageRole.ASSISTANT,
                    parts = listOf(
                        UIMessagePart.Tool(
                            toolCallId = "call-1",
                            toolName = "lookup",
                            input = """{"query":"weather"}""",
                            metadata = GoogleThoughtMetadata("sig-1").toMetadata(),
                        ),
                    ),
                ),
            ),
            params = AssistantGenerationParams(model = Model(modelId = "gemini-3.1-flash-lite")),
            setting = setting,
        )

        val parts = (prompt.messages.single() as Message.Assistant).parts
        val signature = parts.first() as MessagePart.Reasoning
        val call = parts.last() as MessagePart.Tool.Call
        assertEquals("sig-1", signature.encrypted)
        assertEquals("call-1", call.id)
    }

    @Test
    fun `stream frames translate into endpoint-independent stream chunks`() = runBlocking {
        val chunks = buildStreamFrameFlow {
            emitTextDelta("hello")
            emitTextDelta(" world")
            emitToolCallDelta(id = "call-1", name = "lookup", args = """{"query":"x"}""", index = 0)
            emitEnd("stop")
        }.toStreamChunks(AssistantProviderApiType.OPENAI_COMPATIBLE).toList()

        assertTrue(chunks.any { it is com.naira.assistant.ai.chat.StreamChunk.TextDelta && it.text == "hello" })
        assertTrue(chunks.any { it is com.naira.assistant.ai.chat.StreamChunk.ToolCallStart && it.toolName == "lookup" })
        assertTrue(chunks.any { it is com.naira.assistant.ai.chat.StreamChunk.Finish && it.finishReason == "stop" })
    }

    @Test
    fun `Google thought signature store captures and returns call metadata`() {
        val store = GoogleThoughtSignatureStore()
        store.captureResponse(
            Json.parseToJsonElement(
                """{"candidates":[{"content":{"parts":[{"thoughtSignature":"sig-1","functionCall":{"id":"call-1"}}]}}]}""",
            ),
        )
        val metadata = store.take("call-1")
            ?: error("Expected signature metadata")
        val wrapper = UIMessagePart.Tool(
            toolCallId = "call-1",
            toolName = "lookup",
            input = "{}",
            metadata = metadata,
        )
        assertEquals("sig-1", wrapper.metadataAs<GoogleThoughtMetadata>()?.thoughtSignature)
    }
}
