package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.prompt.Prompt
import ai.koog.prompt.dsl.ModerationResult
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.streaming.StreamFrame
import ai.koog.prompt.streaming.buildStreamFrameFlow
import com.naira.assistant.ai.AgentEvent
import com.naira.assistant.ai.AgentFinishReason
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.AssistantSampling
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.RetryPolicy
import com.naira.assistant.ai.chat.ToolApprovalState
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toCustomJsonObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock

class KoogAgentRunnerTest {

    private val setting = createAssistantProviderSetting(
        provider = AssistantProvider.CUSTOM,
        apiKey = "test-key",
        providerBaseUrl = "https://example.test/v1",
    )
    private val model = Model(
        modelId = "test-model",
        displayName = "Test",
        abilities = listOf(ModelAbility.TOOL),
    )

    @Test
    fun `runs tool call through Koog agent and completes with final text`() = runBlocking {
        val specification = lookupSpec()
        val registry = createKoogToolRegistry(listOf(specification)) { call ->
            AssistantToolResult(buildJsonObject { put("result", "found:${call.args["query"]}") })
        }
        val tool = (registry.getTool(specification.name) as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)
        val client = FakeLLMClient(
            responses = listOf(
                Message.Assistant(
                    parts = listOf(
                        MessagePart.Tool.Call(
                            id = "call-1",
                            tool = "lookup",
                            args = """{"query":"time"}""",
                        ),
                    ),
                    metaInfo = ResponseMetaInfo(Clock.System.now()),
                ),
                Message.Assistant(
                    parts = listOf(MessagePart.Text("It is 09:00")),
                    metaInfo = ResponseMetaInfo(Clock.System.now()),
                ),
            ),
        )

        val events = mutableListOf<AgentEvent>()
        flow<AgentEvent> {
            runKoogAgent(
                request = request(
                    messages = listOf(UIMessage.user("What time is it?")),
                    tools = listOf(tool),
                    registry = registry,
                    stream = false,
                ),
                events = this,
                clientFactory = { _, _ -> client },
            )
        }.collect { events += it }

        val finished = events.last() as AgentEvent.Finished
        assertEquals(AgentFinishReason.Completed, finished.reason)
        val toolPart = finished.message.parts.filterIsInstance<UIMessagePart.Tool>().single()
        assertEquals("call-1", toolPart.toolCallId)
        assertTrue(toolPart.isExecuted)
        assertEquals("""{"result":"found:\"time\""}""", (toolPart.output.single() as UIMessagePart.Text).text)
        val textPart = finished.message.parts.filterIsInstance<UIMessagePart.Text>().last()
        assertEquals("It is 09:00", textPart.text)
        assertEquals(2, client.prompts.size)
        val secondPrompt = client.prompts[1]
        val toolResult = secondPrompt.messages
            .filterIsInstance<Message.User>()
            .flatMap { it.parts }
            .filterIsInstance<MessagePart.Tool.Result>()
            .single()
        assertEquals("call-1", toolResult.id)
        assertEquals("""{"result":"found:\"time\""}""", toolResult.output)
        assertTrue(client.closed)
    }

    @Test
    fun `streams tool call, executes it, and appends the assistant reply to the Koog prompt`() = runBlocking {
        val specification = lookupSpec()
        val registry = createKoogToolRegistry(listOf(specification)) { call ->
            AssistantToolResult(buildJsonObject { put("result", "found:${call.args["query"]}") })
        }
        val tool = (registry.getTool(specification.name) as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)
        val client = FakeLLMClient(
            responses = emptyList(),
            streamResponses = listOf(
                listOf(
                    StreamFrame.ToolCallDelta(
                        id = "call-1",
                        name = "lookup",
                        content = """{"query":"x"}""",
                        index = 0,
                    ),
                    StreamFrame.End(finishReason = "tool_calls"),
                ),
                listOf(
                    StreamFrame.TextDelta("done", index = 0),
                    StreamFrame.TextComplete("done", index = 0),
                    StreamFrame.End(finishReason = "stop"),
                ),
            ),
        )
        val events = mutableListOf<AgentEvent>()
        flow<AgentEvent> {
            runKoogAgent(
                request = request(
                    messages = listOf(UIMessage.user("hi")),
                    tools = listOf(tool),
                    registry = registry,
                    stream = true,
                ),
                events = this,
                clientFactory = { _, _ -> client },
            )
        }.collect { events += it }

        val finished = events.last() as AgentEvent.Finished
        assertEquals(AgentFinishReason.Completed, finished.reason)
        val toolPart = finished.message.parts.filterIsInstance<UIMessagePart.Tool>().single()
        assertTrue(toolPart.isExecuted)
        assertEquals("done", finished.message.parts.filterIsInstance<UIMessagePart.Text>().last().text)
        assertEquals(2, client.prompts.size)
        val secondPrompt = client.prompts[1]
        val assistant = secondPrompt.messages.filterIsInstance<Message.Assistant>().single()
        assertEquals("call-1", (assistant.parts.single() as MessagePart.Tool.Call).id)
        val toolResult = secondPrompt.messages
            .filterIsInstance<Message.User>()
            .flatMap { it.parts }
            .filterIsInstance<MessagePart.Tool.Result>()
            .single()
        assertEquals("""{"result":"found:\"x\""}""", toolResult.output)
    }

    @Test
    fun `pauses with awaiting approval when a tool needs permission`() = runBlocking {
        val specification = ToolSpec(
            name = "termux_command",
            description = "Run a terminal command",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("action") { put("type", "string") }
                    putJsonObject("command") { put("type", "string") }
                }
            }.toCustomJsonObject(),
        )
        var executed = false
        val registry = createKoogToolRegistry(listOf(specification)) {
            executed = true
            AssistantToolResult(JsonObject(emptyMap()))
        }
        val tool = (registry.getTool(specification.name) as KoogAssistantTool)
            .toAssistantTool(parallelizable = false)
        val client = FakeLLMClient(
            responses = listOf(
                Message.Assistant(
                    parts = listOf(
                        MessagePart.Tool.Call(
                            id = "call-1",
                            tool = "termux_command",
                            args = """{"action":"run_command","command":"bash setup.sh"}""",
                        ),
                    ),
                    metaInfo = ResponseMetaInfo(Clock.System.now()),
                ),
            ),
        )

        val events = mutableListOf<AgentEvent>()
        flow<AgentEvent> {
            runKoogAgent(
                request = request(
                    messages = listOf(UIMessage.user("run it")),
                    tools = listOf(tool),
                    registry = registry,
                    stream = false,
                ),
                events = this,
                clientFactory = { _, _ -> client },
            )
        }.collect { events += it }

        val finished = events.last() as AgentEvent.Finished
        assertEquals(AgentFinishReason.AwaitingApproval(setOf("call-1")), finished.reason)
        val toolPart = finished.message.parts.filterIsInstance<UIMessagePart.Tool>().single()
        assertEquals(ToolApprovalState.Pending, toolPart.approvalState)
        assertEquals(false, executed)
    }

    private fun request(
        messages: List<UIMessage>,
        tools: List<com.naira.assistant.ai.core.Tool>,
        registry: ai.koog.agents.core.tools.ToolRegistry,
        stream: Boolean,
    ) = KoogAgentRequest(
        setting = setting,
        model = model,
        params = AssistantSampling.params(model, ReasoningLevel.AUTO),
        llmModel = model.toKoogModel(setting),
        messages = messages,
        tools = tools,
        toolRegistry = registry,
        stream = stream,
        maxSteps = 10,
        maxParallelToolCalls = 4,
        toolTimeoutMillis = 5_000,
        retryPolicy = RetryPolicy.NONE,
    )

    private fun lookupSpec() = ToolSpec(
        name = "lookup",
        description = "Look up a value",
        parameters = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("query") { put("type", "string") }
            }
            put("required", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive("query"))
            })
        }.toCustomJsonObject(),
    )

    private class FakeLLMClient(
        private val responses: List<Message.Assistant>,
        private val streamResponses: List<List<StreamFrame>> = emptyList(),
    ) : LLMClient() {
        val prompts = mutableListOf<Prompt>()
        var closed = false
        private var index = 0
        private var streamIndex = 0

        override suspend fun execute(
            prompt: Prompt,
            model: LLModel,
            tools: List<ToolDescriptor>,
        ): Message.Assistant {
            prompts += prompt
            return responses[index++]
        }

        override fun executeStreaming(
            prompt: Prompt,
            model: LLModel,
            tools: List<ToolDescriptor>,
        ): Flow<StreamFrame> {
            prompts += prompt
            val frames = streamResponses[streamIndex++]
            return flow {
                frames.forEach { frame -> emit(frame) }
            }
        }

        override suspend fun moderate(prompt: Prompt, model: LLModel): ModerationResult {
            throw UnsupportedOperationException()
        }

        override fun llmProvider(): LLMProvider = LLMProvider.OpenAI

        override fun close() {
            closed = true
        }
    }
}
