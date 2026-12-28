package com.naira.assistant.ai

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.koog.createKoogToolRegistry
import com.naira.assistant.ai.koog.normalizeOpenRouterAuthorization
import com.naira.assistant.ai.koog.sanitizeOpenRouterApiKey
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderApiType
import com.naira.assistant.domain.settings.AssistantProviderBaseUrlPolicy
import com.naira.assistant.domain.settings.AssistantThinkingMode
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.ai.koog.ProviderTool
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.lookupDefinition
import com.naira.assistant.core.tools.skill.withSkillCatalog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        var receivedName: String? = null
        var receivedArgs: JsonObject? = null
        val blueprint = ToolRegistry.find("get_current_time")
            ?: error("get_current_time must be registered.")
        val registry = createKoogToolRegistry(listOf(blueprint), executeTool = { name, args ->
            receivedName = name
            receivedArgs = args
            ToolExecutionResult(text = buildJsonObject { put("time", "09:00") }.toString())
        })
        val schema = blueprint.parameters
        val properties = schema.getValue("properties").jsonObject
        assertTrue("timezone" in properties)
        assertFalse("action" in properties)
        val tool = registry.getTool("get_current_time") as ProviderTool

        tool.execute(buildJsonObject { put("timezone", "UTC") })

        assertEquals("get_current_time", receivedName)
        assertEquals("UTC", receivedArgs?.getValue("timezone")?.jsonPrimitive?.content)
    }

    @Test
    fun `empty skill catalog still states that no skills are available`() {
        val prompt = "Base instructions".withSkillCatalog("")

        assertTrue(prompt.startsWith("Base instructions"))
        assertTrue(prompt.contains("<skill_catalog>"))
        assertTrue(prompt.contains("</skill_catalog>"))
        assertTrue(prompt.contains("No skills are available."))
    }

    @Test
    fun `skill catalog adds names and descriptions without inlining bodies`() {
        val catalog = """
            <available_skills>
            - refund_tone.md: How to word a refund reply.
            </available_skills>
        """.trimIndent()
        val prompt = "Base instructions".withSkillCatalog(catalog)

        assertTrue(prompt.contains("<skill_catalog>"))
        assertTrue(prompt.contains("- refund_tone.md: How to word a refund reply."))
        assertTrue(prompt.contains("Read a relevant skill with skill_read"))
        assertFalse(prompt.contains("Apologise once."))
        assertTrue(prompt.trimEnd().endsWith("reading it."))
    }

    @Test
    fun `skill tools are the five saved Markdown tools`() {
        val names = ToolRegistry.definitions.map { it.name }.toSet()

        assertTrue(
            setOf("skill_list", "skill_read", "skill_create", "skill_edit", "skill_delete")
                .all { it in names },
        )
        assertFalse("find_skills" in names)
        assertFalse("get_skill" in names)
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
    fun `guidance is selected only for a switched-off tool the wording asks for`() {
        val guidance = mapOf(
            "shell_exec" to "Turn it on in Settings → Terminal.",
            "another_tool" to "Unused guidance.",
        )

        assertEquals(
            "Turn it on in Settings → Terminal.",
            unavailableToolGuidanceFor(listOf("create_alarm", "shell_exec"), guidance),
        )
        // Nothing is added on a turn that does not ask for the capability.
        assertEquals(null, unavailableToolGuidanceFor(listOf("create_alarm"), guidance))
        assertEquals(null, unavailableToolGuidanceFor(listOf("shell_exec"), emptyMap()))
    }

    @Test
    fun `a switched-off capability note keeps the prompt and forbids pretending`() {
        val prompt = "Base instructions".withUnavailableToolGuidance("Turn it on in Settings → Terminal.")

        assertTrue(prompt.startsWith("Base instructions"))
        assertTrue(prompt.contains("<unavailable_capability>"))
        assertTrue(prompt.contains("Turn it on in Settings → Terminal."))
        // The note is conditional: the intent reading can be wrong, and it must not claim a run.
        assertTrue(prompt.contains("ignore this note"))
        assertTrue(prompt.contains("never claim to have run anything"))
    }

    @Test
    fun `skill tools are offered only while skill access is enabled`() {
        val names = com.naira.assistant.presentation.skills.SkillManagement.tools.map { it.name }
        assertEquals(
            listOf("skill_list", "skill_read", "skill_create", "skill_edit", "skill_delete"),
            names,
        )
    }

    @Test
    fun `normalizes OpenRouter authorization to one bearer header`() {
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .addHeader("Authorization", "Bearer old-key")
            .addHeader("Authorization", "Bearer openrouter-key")
            .build()

        val normalized = normalizeOpenRouterAuthorization(request)

        assertEquals(listOf("Bearer openrouter-key"), normalized.headers.values("Authorization"))
    }

    @Test
    fun `normalizes doubled Bearer prefix in authorization header`() {
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer Bearer sk-or-v1-abc")
            .build()

        val normalized = normalizeOpenRouterAuthorization(request)

        assertEquals(listOf("Bearer sk-or-v1-abc"), normalized.headers.values("Authorization"))
    }

    @Test
    fun `sanitizes pasted OpenRouter keys`() {
        assertEquals("sk-or-v1-abc", sanitizeOpenRouterApiKey("Bearer Bearer \"sk-or-v1-abc\""))
        assertEquals("sk-or-v1-abc", sanitizeOpenRouterApiKey("  bearer sk-or-v1-abc  "))
        assertEquals("sk-or-v1-abc", sanitizeOpenRouterApiKey("sk-or-v1-abc"))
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
    fun `uses provider metadata for configured and fixed API base URLs`() {
        val openRouter = createAssistantProviderSetting(
            provider = AssistantProvider.OPENROUTER,
            apiKey = " openrouter-key ",
        )
        assertEquals("openrouter-key", openRouter.apiKey)
        assertEquals("https://openrouter.ai/api/v1", openRouter.baseUrl)
        assertEquals(AssistantProviderApiType.OPENAI_COMPATIBLE, openRouter.apiType)

        val tokensBd = createAssistantProviderSetting(
            provider = AssistantProvider.TOKENS_BD,
            apiKey = " tok_live-test ",
        )
        assertEquals("tok_live-test", tokensBd.apiKey)
        assertEquals("https://tokens.bd/v1", tokensBd.baseUrl)

        val gemini = createAssistantProviderSetting(
            provider = AssistantProvider.GEMINI,
            apiKey = " gemini-key ",
        )
        assertEquals("gemini-key", gemini.apiKey)
        assertEquals("https://generativelanguage.googleapis.com", gemini.baseUrl)
        assertEquals(AssistantProviderApiType.GEMINI, gemini.apiType)

        val custom = createAssistantProviderSetting(
            provider = AssistantProvider.CUSTOM,
            apiKey = " custom-key ",
            providerBaseUrl = " https://custom.example/v1 ",
        )
        assertEquals("custom-key", custom.apiKey)
        assertEquals("https://custom.example/v1", custom.baseUrl)

        val tokensBdWithOverride = createAssistantProviderSetting(
            provider = AssistantProvider.TOKENS_BD,
            apiKey = "tokens-key",
            providerBaseUrl = "https://ignored.example/v1",
        )
        assertEquals(AssistantProvider.TOKENS_BD.info.defaultBaseUrl, tokensBdWithOverride.baseUrl)
    }

    @Test
    fun `stores assistant provider metadata in each provider definition`() {
        assertEquals(AssistantProviderApiType.GEMINI, AssistantProvider.GEMINI.info.apiType)
        assertEquals("gemini-3.1-flash-lite", AssistantProvider.GEMINI.info.defaultModelId)
        assertEquals(AssistantProviderBaseUrlPolicy.NONE, AssistantProvider.GEMINI.info.baseUrlPolicy)
        assertEquals("https://openrouter.ai/api/v1", AssistantProvider.OPENROUTER.info.defaultBaseUrl)
        assertEquals("openrouter/free", AssistantProvider.OPENROUTER.info.fallbackModelId)
        assertEquals(AssistantProviderBaseUrlPolicy.OPTIONAL_OVERRIDE, AssistantProvider.OPENROUTER.info.baseUrlPolicy)
        assertEquals("https://tokens.bd/v1", AssistantProvider.TOKENS_BD.info.defaultBaseUrl)
        assertEquals(AssistantProviderBaseUrlPolicy.FIXED, AssistantProvider.TOKENS_BD.info.baseUrlPolicy)
        assertEquals(AssistantProviderBaseUrlPolicy.REQUIRED, AssistantProvider.CUSTOM.info.baseUrlPolicy)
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
        var receivedArgs: JsonObject? = null
        val definition = lookupDefinition()
        val registry = createKoogToolRegistry(listOf(definition), executeTool = { _, args ->
            receivedArgs = args
            ToolExecutionResult(text = buildJsonObject { put("result", "found") }.toString())
        })
        val schema = definition.parameters
        assertEquals(
            "string",
            schema.getValue("properties").jsonObject.getValue("query").jsonObject
                .getValue("type").jsonPrimitive.content,
        )
        assertEquals(
            listOf("query"),
            schema.getValue("required").jsonArray.map { it.jsonPrimitive.content },
        )
        val tool = registry.getTool("lookup") as ProviderTool

        val result = tool.execute(buildJsonObject { put("query", "test") })

        assertEquals("test", receivedArgs?.getValue("query")?.jsonPrimitive?.content)
        assertEquals("""{"result":"found"}""", result.text)
    }

    @Test
    fun `high impact tools do not request runtime approval`() {
        val definition = ToolRegistry.find("tap_screen")
            ?: error("tap_screen must be registered.")
        val registry = createKoogToolRegistry(listOf(definition), executeTool = { _, _ ->
            error("Execution must not be needed to evaluate approval.")
        })
        val tool = registry.getTool("tap_screen") as ProviderTool

        assertEquals(false, tool.requiresApproval("{}"))
    }

    @Test
    fun `registered privacy and destructive tools require settings permission`() {
        val protectedTools = setOf(
            "read_screen", "capture_screen", "tap_screen", "open_app",
            "read_note", "create_note", "update_note", "delete_note",
            "read_todo", "create_todo", "update_todo", "delete_todo",
            "create_calendar_event", "delete_calendar_event",
            "create_reminder", "delete_reminder",
            "create_alarm", "delete_alarm",
            "get_current_time", "get_device_info", "control_flashlight",
            "compose_email", "compose_text_message", "share_text",
            "shell_exec", "file_write",
            "memory_remember", "memory_write", "memory_delete",
        )

        assertTrue(protectedTools.all { it in ToolRegistry.settingsPermissionRequiredNames })
        assertFalse("live_weather_report" in ToolRegistry.settingsPermissionRequiredNames)
        assertFalse("get_naira_info" in ToolRegistry.settingsPermissionRequiredNames)
        assertTrue(ToolRegistry.find("get_naira_info") != null)
    }

    @Test
    fun `only read-only app tools are marked safe for parallel execution`() {
        val parallelToolNames = ToolRegistry.definitions
            .filter { ToolRegistry.isParallelizable(it.name) }
            .map { it.name }
            .toSet()

        assertEquals(
            setOf(
                "live_weather_report",
                "get_live_cricket_scores",
                "get_cricket_matches",
                "get_cricket_scorecard",
                "search_wikipedia",
                "read_wikipedia_article",
            ),
            parallelToolNames,
        )
    }

    @Test
    fun `adds bounded delegation tool schema`() {
        val definition = AgentOrchestrator.toolDefinition()
        val taskSchema = definition.parameters["properties"]!!.jsonObject
            .getValue("tasks").jsonObject

        assertEquals("array", taskSchema.getValue("type").jsonPrimitive.content)
        val itemProperties = taskSchema.getValue("items").jsonObject
            .getValue("properties").jsonObject
        assertTrue(itemProperties.containsKey("role"))
        assertTrue(itemProperties.containsKey("task"))
    }
}
