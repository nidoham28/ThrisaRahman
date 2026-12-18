package com.naira.assistant.ai

import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toCustomJsonObject
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.naira.assistant.domain.settings.AssistantThinkingMode
import com.naira.assistant.domain.settings.AssistantProviderApiType
import com.naira.assistant.domain.settings.AssistantProviderBaseUrlPolicy
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.naira.assistant.ai.core.InputSchema
import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.provider.openrouter.normalizeOpenRouterAuthorization
import com.naira.assistant.ai.provider.openrouter.sanitizeOpenRouterApiKey
import com.naira.assistant.ai.provider.google.GoogleJsonCodec
import com.naira.assistant.ai.provider.openai_compatible.OpenAICompatibleJsonCodec
import com.naira.assistant.ai.provider.openrouter.OpenRouterJsonCodec
import com.naira.assistant.domain.settings.AssistantProvider
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantApiServiceTest {
    @Test
    fun `maps assistant thinking settings to provider reasoning levels`() {
        assertEquals(ReasoningLevel.AUTO, AssistantThinkingMode.AUTO.toReasoningLevel())
        assertEquals(ReasoningLevel.OFF, AssistantThinkingMode.OFF.toReasoningLevel())
    }

    @Test
    fun `adds reasoning ability only for models that support it`() {
        val reasoningModel = createAssistantModel("gemini-3.8-flash")
        val nonReasoningModel = createAssistantModel("gemini-2.0-flash")

        assertTrue(ModelAbility.REASONING in reasoningModel.abilities)
        assertFalse(ModelAbility.REASONING in nonReasoningModel.abilities)
        assertTrue(ModelAbility.TOOL in reasoningModel.abilities)
        assertTrue(ModelAbility.TOOL in nonReasoningModel.abilities)
    }

    @Test
    fun `keeps tool calling available for model IDs absent from the capability registry`() {
        val unknownModel = createAssistantModel("unregistered-custom-model")
        val openRouterAlias = createAssistantModel("openrouter/auto")
        val customModel = createAssistantModel("custom-model")

        assertTrue(ModelAbility.TOOL in unknownModel.abilities)
        assertTrue(ModelAbility.TOOL in openRouterAlias.abilities)
        assertTrue(ModelAbility.TOOL in customModel.abilities)
    }

    @Test
    fun `maps a declared tool schema to a directly callable agent tool`() = runBlocking {
        var received: com.naira.assistant.domain.FunctionCall? = null
        val spec = ToolRegistry.find("device_management")
            ?: error("Device management must be registered.")

        val tool = spec.toAgentTool { call ->
            received = call
            AssistantToolResult(buildJsonObject { put("time", "09:00") })
        }
        val schema = tool.parameters() as InputSchema.Obj

        assertEquals("device_management", tool.name)
        assertTrue(schema.properties.containsKey("timezone"))
        assertEquals(listOf("action"), schema.required)
        tool.execute(buildJsonObject {
            put("action", "get_current_time")
            put("timezone", "UTC")
        })
        assertEquals("device_management", received?.name)
        assertEquals("get_current_time", received?.args?.getValue("action")?.jsonPrimitive?.content)
        assertEquals("UTC", received?.args?.getValue("timezone")?.jsonPrimitive?.content)
    }

    @Test
    fun `adds current tool IDs to the system prompt in alphabetical order`() {
        val prompt = "System instructions".withAvailableToolCatalog(
            listOf("zeta_tool", "alpha_tool", "alpha_tool") +
                ToolRegistry.definitions.map(ToolSpec::name),
        )

        assertTrue(prompt.contains("<tools_catalog>"))
        assertTrue(prompt.contains("call the registered tools below directly"))
        assertTrue(prompt.contains("- memory_management"))
        assertTrue(prompt.contains("- notes_management"))
        assertTrue(prompt.indexOf("- alpha_tool") < prompt.indexOf("- zeta_tool"))
        assertTrue(prompt.contains("</tools_catalog>"))
        assertFalse(prompt.contains("tool_name"))
        assertEquals(1, Regex("- alpha_tool").findAll(prompt).count())
    }

    @Test
    fun `does not advertise tool calling for a known model without tool support`() {
        val imageGenerationModel = createAssistantModel("gemini-2.5-flash-image")

        assertFalse(ModelAbility.TOOL in imageGenerationModel.abilities)
    }

    @Test
    fun `tool-less models are instructed not to claim tool execution`() {
        val prompt = "Base instructions".withToolCapabilityNotice(supportsTools = false)

        assertTrue(prompt.startsWith("Base instructions"))
        assertTrue(prompt.contains("cannot call tools"))
        assertTrue(prompt.contains("tool-capable model"))
        assertEquals(
            "Base instructions",
            "Base instructions".withToolCapabilityNotice(supportsTools = true),
        )
    }

    @Test
    fun `skill finder is only added when the skill tools are declared`() {
        // A Live voice session declares concrete tools and has no find_skills, so naming it
        // there would send the model after a function it cannot call.
        assertEquals(
            "Base instructions",
            "Base instructions".withSkillWorkflow(skillsAvailable = false),
        )

        val prompt = "Base instructions".withSkillWorkflow(skillsAvailable = true)

        assertTrue(prompt.startsWith("Base instructions"))
        // Named distinctly from the prompt's own <skills> guidance section so the document never
        // contains two different elements with the same name.
        assertTrue(prompt.contains("<skill_playbooks>"))
        assertTrue(prompt.trimEnd().endsWith("</skill_playbooks>"))
        assertTrue(prompt.contains("find_skills"))
        assertTrue(prompt.contains("get_skill"))
        assertTrue(prompt.contains("call the named registered tool directly with the step's arguments"))
        // The finder must never be described as a way to reach tools.
        assertTrue(prompt.contains("It never returns tools or schemas"))
    }

    @Test
    fun `normalizes OpenRouter authorization to one bearer header`() {
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .addHeader("Authorization", "Bearer old-key")
            .addHeader("Authorization", "Bearer openrouter-key")
            .build()

        val normalized = normalizeOpenRouterAuthorization(request)

        assertEquals(
            listOf("Bearer openrouter-key"),
            normalized.headers.values("Authorization"),
        )
    }

    @Test
    fun `normalizes doubled Bearer prefix in authorization header`() {
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer Bearer sk-or-v1-abc")
            .build()

        val normalized = normalizeOpenRouterAuthorization(request)

        assertEquals(
            listOf("Bearer sk-or-v1-abc"),
            normalized.headers.values("Authorization"),
        )
    }

    @Test
    fun `sanitizes pasted OpenRouter keys`() {
        assertEquals(
            "sk-or-v1-abc",
            sanitizeOpenRouterApiKey("Bearer Bearer \"sk-or-v1-abc\""),
        )
        assertEquals(
            "sk-or-v1-abc",
            sanitizeOpenRouterApiKey("  bearer sk-or-v1-abc  "),
        )
        assertEquals(
            "sk-or-v1-abc",
            sanitizeOpenRouterApiKey("sk-or-v1-abc"),
        )
    }

    @Test
    fun `uses sanitized OpenRouter key in provider settings`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.OPENROUTER,
            apiKey = "Bearer \"sk-or-v1-abc\"",
        )

        assertEquals("sk-or-v1-abc", setting.apiKey)
    }

    @Test
    fun `does not modify authorization for other hosts`() {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta")
            .addHeader("Authorization", "Bearer gemini-key")
            .build()

        assertEquals(request, normalizeOpenRouterAuthorization(request))
    }

    @Test
    fun `uses OpenRouter OpenAI-compatible chat settings`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.OPENROUTER,
            apiKey = " openrouter-key ",
        )

        assertEquals("openrouter-key", setting.apiKey)
        assertEquals("https://openrouter.ai/api/v1", setting.baseUrl)
        assertEquals(AssistantProviderApiType.OPENAI_COMPATIBLE, setting.apiType)
        assertSame(OpenRouterJsonCodec, setting.codec)
    }

    @Test
    fun `uses Tokens BD OpenAI-compatible chat settings`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.TOKENS_BD,
            apiKey = " tok_live-test ",
        )

        assertEquals("tok_live-test", setting.apiKey)
        assertEquals("https://tokens.bd/v1", setting.baseUrl)
        assertSame(OpenAICompatibleJsonCodec, setting.codec)
    }

    @Test
    fun `uses the native Gemini API endpoint`() {
        val setting = createAssistantProviderSetting(
            provider = AssistantProvider.GEMINI,
            apiKey = " gemini-key ",
        )

        assertEquals("gemini-key", setting.apiKey)
        assertEquals(AssistantProviderApiType.GEMINI, setting.apiType)
        assertSame(GoogleJsonCodec, setting.codec)
        assertEquals(
            "https://generativelanguage.googleapis.com",
            setting.baseUrl,
        )
    }

    @Test
    fun `stores assistant provider metadata in each provider definition`() {
        assertEquals(AssistantProviderApiType.GEMINI, AssistantProvider.GEMINI.info.apiType)
        assertEquals("gemini-3.1-flash-lite", AssistantProvider.GEMINI.info.defaultModelId)
        assertEquals(AssistantProviderBaseUrlPolicy.NONE, AssistantProvider.GEMINI.info.baseUrlPolicy)

        assertEquals(
            "https://openrouter.ai/api/v1",
            AssistantProvider.OPENROUTER.info.defaultBaseUrl,
        )
        assertEquals("openrouter/free", AssistantProvider.OPENROUTER.info.fallbackModelId)
        assertEquals(
            AssistantProviderBaseUrlPolicy.OPTIONAL_OVERRIDE,
            AssistantProvider.OPENROUTER.info.baseUrlPolicy,
        )

        assertEquals(
            "https://tokens.bd/v1",
            AssistantProvider.TOKENS_BD.info.defaultBaseUrl,
        )
        assertEquals(
            AssistantProviderBaseUrlPolicy.FIXED,
            AssistantProvider.TOKENS_BD.info.baseUrlPolicy,
        )
        assertEquals(AssistantProviderBaseUrlPolicy.REQUIRED, AssistantProvider.CUSTOM.info.baseUrlPolicy)
    }

    @Test
    fun `uses provider metadata for configured and fixed API base URLs`() {
        val custom = createAssistantProviderSetting(
            provider = AssistantProvider.CUSTOM,
            apiKey = " custom-key ",
            providerBaseUrl = " https://custom.example/v1 ",
        )
        assertEquals("custom-key", custom.apiKey)
        assertEquals("https://custom.example/v1", custom.baseUrl)
        assertSame(OpenAICompatibleJsonCodec, custom.codec)

        val tokensBd = createAssistantProviderSetting(
            provider = AssistantProvider.TOKENS_BD,
            apiKey = "tokens-key",
            providerBaseUrl = "https://ignored.example/v1",
        )
        assertEquals(AssistantProvider.TOKENS_BD.info.defaultBaseUrl, tokensBd.baseUrl)
    }

    @Test
    fun `requires HTTPS for custom API base URLs`() {
        assertEquals(
            "https://tts.example/v1",
            validateHttpsBaseUrl(" https://tts.example/v1 ", "Custom TTS"),
        )

        listOf("http://tts.example/v1", "tts.example/v1", "https:///v1").forEach { baseUrl ->
            val error = runCatching {
                validateHttpsBaseUrl(baseUrl, "Custom TTS")
            }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("HTTPS"))
        }
    }

    @Test
    fun `maps app tool schemas and results to ai tools`() = runBlocking {
        var executedArgs = false
        val spec = ToolSpec(
            name = "lookup",
            description = "Look up a value",
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("query") { put("type", "string") }
                }
                put("required", buildJsonArray {
                    add(JsonPrimitive("query"))
                })
            }.toCustomJsonObject(),
        )

        val tool = spec.toAgentTool { call ->
            executedArgs = call.args["query"]?.toString() == "\"test\""
            AssistantToolResult(buildJsonObject { put("result", "found") })
        }

        val schema = tool.parameters() as InputSchema.Obj
        assertEquals("string", schema.properties.getValue("query").jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals(listOf("query"), schema.required)
        val result = tool.execute(buildJsonObject { put("query", "test") })
        assertEquals(true, executedArgs)
        assertEquals(
            """{"result":"found"}""",
            (result.single() as UIMessagePart.Text).text,
        )
    }

    @Test
    fun `non-object tool arguments return an error without executing the tool`() = runBlocking {
        var executed = false
        val spec = ToolSpec(
            name = "lookup",
            description = "Look up a value",
            parameters = buildJsonObject {
                put("type", "object")
            }.toCustomJsonObject(),
        )
        val tool = spec.toAgentTool {
            executed = true
            AssistantToolResult(buildJsonObject { put("result", "found") })
        }

        val result = tool.execute(JsonPrimitive("invalid"))

        assertFalse(executed)
        assertEquals(
            """{"error":"Tool 'lookup' arguments must be a JSON object."}""",
            (result.single() as UIMessagePart.Text).text,
        )
    }

    @Test
    fun `high impact tools do not request runtime approval`() {
        val spec = ToolSpec(
            name = "phone_control",
            description = "Interact with the current phone",
            parameters = buildJsonObject { put("type", "object") }.toCustomJsonObject(),
        )
        val tool = spec.toAgentTool {
            error("Execution must not be needed to evaluate approval.")
        }

        assertEquals(false, tool.needsApproval(buildJsonObject {}))
    }

    @Test
    fun `keeps routine read tools automatic`() {
        val spec = ToolSpec(
            name = "get_current_time",
            description = "Get local time",
            parameters = buildJsonObject { put("type", "object") }.toCustomJsonObject(),
        )
        val tool = spec.toAgentTool {
            error("Execution must not be needed to evaluate approval.")
        }

        assertEquals(false, tool.needsApproval(buildJsonObject {}))
    }

    @Test
    fun `registered privacy and destructive tools require settings permission`() {
        val protectedTools = setOf(
            "phone_control",
            "memory_management",
            "notes_management",
            "todo_management",
            "calendar_management",
            "reminder_management",
            "alarm_management",
            "device_management",
            "communicate_management",
        )

        assertTrue(protectedTools.all { it in ToolRegistry.settingsPermissionRequiredNames })
        assertFalse("get_current_time" in ToolRegistry.settingsPermissionRequiredNames)
        assertFalse("live_weather_report" in ToolRegistry.settingsPermissionRequiredNames)
        assertFalse("naira_information" in ToolRegistry.settingsPermissionRequiredNames)
        assertTrue(ToolRegistry.find("naira_information") != null)
    }

    @Test
    fun `only read-only app tools are marked safe for parallel execution`() {
        val parallelToolNames = ToolRegistry.definitions
            .filter { ToolRegistry.isParallelizable(it.name) }
            .map { it.name }
            .toSet()

        assertEquals(
            setOf(
                "live_cricket_report",
                "live_weather_report",
            ),
            parallelToolNames,
        )
        assertFalse("notes_management" in parallelToolNames)
        assertFalse("todo_management" in parallelToolNames)
        assertFalse("calendar_management" in parallelToolNames)
        assertFalse("device_management" in parallelToolNames)
        assertFalse("multimedia_management" in parallelToolNames)
        assertFalse("random_management" in parallelToolNames)
        assertFalse("open_app" in parallelToolNames)
    }

    @Test
    fun `adds bounded delegation tool schema`() {
        val definition = AgentOrchestrator.toolDefinition()
        val taskSchema = definition.parameters.toKotlinxJsonObject()["properties"]!!.jsonObject
            .getValue("tasks").jsonObject

        assertEquals("array", taskSchema.getValue("type").jsonPrimitive.content)
        assertEquals(
            AgentOrchestrator.MAX_SPECIALISTS,
            taskSchema.getValue("maxItems").jsonPrimitive.content.toInt(),
        )
    }
}
