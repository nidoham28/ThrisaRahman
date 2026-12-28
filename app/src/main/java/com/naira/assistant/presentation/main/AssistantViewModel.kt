package com.naira.assistant.presentation.main

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.naira.assistant.ai.AgentOrchestrator
import com.naira.assistant.ai.DelegationProgress
import com.naira.assistant.ai.AssistantApiService
import com.naira.assistant.ai.toReasoningLevel
import com.naira.assistant.core.prompt.Instructions
import com.naira.assistant.core.database.chat.ChatAuthor
import com.naira.assistant.core.database.chat.ChatMessage
import com.naira.assistant.core.database.chat.ChatSession
import com.naira.assistant.core.database.chat.SqliteChatDatabase
import com.naira.assistant.core.sync.SupabaseChatHistoryStore
import com.naira.assistant.core.prompt.user.User
import com.naira.assistant.core.service.image.InlineImage
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.sync.SupabaseApiKeyStore
import com.naira.assistant.tool.ToolManager
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.parseToolArguments
import com.naira.assistant.core.tools.skill.SkillManager
import com.naira.assistant.core.tools.skill.SkillOffer
import com.naira.assistant.core.tools.skill.withSkillCatalog
import com.naira.assistant.core.tools.memory.MemoryManager
import com.naira.assistant.core.tools.memory.MemoryOffer
import com.naira.assistant.core.tools.memory.withMemoryContext
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderBaseUrlPolicy
import com.naira.assistant.domain.settings.AssistantThinkingMode
import com.naira.assistant.domain.settings.SensitiveContentSettingsStorage
import com.naira.assistant.domain.settings.AccountSettingsStorage
import com.naira.assistant.domain.settings.AssistantLanguage
import com.naira.assistant.domain.settings.AssistantSettingsStorage
import com.naira.assistant.domain.settings.Gender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.naira.assistant.ai.AgentEvent
import com.naira.assistant.ai.AgentFinishReason
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.chat.ToolApprovalState
import com.naira.assistant.ai.chat.UIMessage as AgentMessage
import com.naira.assistant.ai.chat.UIMessagePart as AgentPart
import androidx.core.net.toUri
import com.naira.assistant.ai.IntentResolver
import com.naira.assistant.ai.ResolvedRequest
import com.naira.assistant.ai.compactConversationHistory
import com.naira.assistant.core.sound.VoiceSessionFactory
import com.naira.assistant.core.sound.VideoPlaybackController
import com.naira.assistant.core.sound.live.GeminiLiveFunctionDeclaration
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** One bubble in the chat UI. Kept separate from the AI module's message model. */
data class UiMessage(
    val id: Long,
    val text: String,
    val isUser: Boolean,
    val isError: Boolean = false,
    val imageUri: String? = null,
    val imageSavedTo: String? = null,
    val toolCalls: List<UiToolCall> = emptyList(),
    /**
     * True only for a bubble that already holds the model's answer, so the voice
     * loop never speaks an empty placeholder or a tool-progress walkthrough.
     */
    val isAssistantReply: Boolean = false,
)

/** One tool call performed during an assistant turn, for display in the chat bubble. */
data class UiToolCall(
    val id: String,
    val name: String,
    val input: String,
    val isRunning: Boolean,
    val isError: Boolean,
    val result: String,
    val approvalPending: Boolean = false,
)

private data class AgentRunContext(
    val userId: Long,
    val assistantId: Long,
    val requestHistory: List<AgentMessage>,
    val provider: AssistantProvider,
    val modelId: String,
    val providerBaseUrl: String?,
    val apiKey: String,
    val reasoningLevel: ReasoningLevel,
    val streaming: Boolean,
    val requestGeneration: Long,
    val attachedImage: InlineImage.Loaded?,
    val resolvedRequest: ResolvedRequest? = null,
    var generatedImageUri: String? = null,
    var generatedImageSavedTo: String? = null,
)

/** A run paused on a tool that needs the user's approval before it can continue. */
private data class PendingAgentRun(
    val context: AgentRunContext,
    val assistantMessage: AgentMessage,
)

private val toolDisplayJson = Json { prettyPrint = true }
private const val AGENT_STEP_LIMIT_MESSAGE =
    "I used up this turn's tool budget before finishing. This is how far I got — say \"keep going\" " +
            "and I will continue from exactly here."

/** Pretty-prints a JSON string; returns null when the text is not valid JSON. */
private fun String.toPrettyJsonOrNull(): String? = runCatching {
    toolDisplayJson.encodeToString(
        kotlinx.serialization.json.JsonElement.serializer(),
        Json.parseToJsonElement(this),
    )
}.getOrNull()

/**
 * Maps the AI module's tool parts into the flat display model shown in chat
 * bubbles. Pure function (no Android deps) so it can be unit tested.
 *
 * While a call is still streaming, its input is partial JSON that fails to
 * parse — the raw text is kept as-is in that case.
 */
internal fun List<AgentPart.Tool>.toUiToolCalls(): List<UiToolCall> = map { tool ->
    val rawResult = tool.output.filterIsInstance<AgentPart.Text>()
        .joinToString(separator = "\n") { it.text }
        .trim()
    val parsed = runCatching { Json.parseToJsonElement(rawResult.ifBlank { "{}" }).jsonObject }
        .getOrNull()
    val specialistFailure = (parsed?.get("specialists") as? JsonArray)
        ?.any { specialist ->
            (specialist as? JsonObject)
                ?.get("error")
                ?.jsonPrimitive
                ?.booleanOrNull == true
        } == true
    val executionFailure =
        (parsed?.get("success") as? JsonPrimitive)?.booleanOrNull == false
    val approvalPending = tool.approvalState is ToolApprovalState.Pending
    UiToolCall(
        id = tool.toolCallId,
        name = tool.toolName,
        input = tool.input.toPrettyJsonOrNull() ?: tool.input,
        isRunning = !tool.isExecuted && !approvalPending,
        isError = parsed?.containsKey("error") == true ||
                executionFailure ||
                specialistFailure,
        result = when {
            rawResult.isBlank() -> ""
            else -> rawResult.toPrettyJsonOrNull() ?: rawResult
        },
        approvalPending = approvalPending,
    )
}

internal fun resolveAssistantModelId(
    provider: AssistantProvider,
    configuredOpenRouterModelId: String?,
    configuredCustomModelId: String? = null,
    configuredGeminiModelId: String? = null,
    configuredTokensBdModelId: String? = null,
): String {
    val configuredModelId = when (provider) {
        AssistantProvider.GEMINI -> configuredGeminiModelId
        AssistantProvider.OPENROUTER -> configuredOpenRouterModelId
        AssistantProvider.TOKENS_BD -> configuredTokensBdModelId
        AssistantProvider.CUSTOM -> configuredCustomModelId
    }
    return configuredModelId
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: provider.info.fallbackModelId
}

/** OpenRouter response bodies that mean "the request carried no usable API key". */
private val OPENROUTER_KEY_REJECTED = listOf(
    "Missing Authentication header",
    "No auth credentials found",
    "No cookie auth credentials found",
    "User not found",
)

/** Translates a chat failure into the text shown in the error bubble. */
internal fun assistantErrorText(t: Throwable, provider: AssistantProvider): String {
    val message = t.message.orEmpty()
    return when {
        // OpenRouter returns these bodies for unparseable or unknown keys;
        // show what a correct key looks like instead of the raw API text.
        provider == AssistantProvider.OPENROUTER &&
                OPENROUTER_KEY_REJECTED.any { message.contains(it, ignoreCase = true) } ->
            "OpenRouter rejected your API key. Save a valid key starting with " +
                    "sk-or- in Settings → Providers & API Keys → API Keys.\n$message"
        message.contains("401") || message.contains("403") ->
            "Authentication failed. Check your ${provider.displayName} API key.\n$message"
        message.contains("429") || message.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ->
            "${provider.displayName} rate limit reached. Try again later.\n$message"
        message.contains("timeout", ignoreCase = true) || t is java.io.IOException ->
            "Network error. Check your connection and try again.\n$message"
        message.isNotBlank() -> message
        else -> "Unexpected error: ${t::class.simpleName}"
    }
}

internal fun assistantResponseText(
    response: String?,
    currentText: String,
    stepLimitReached: Boolean,
): String {
    response?.takeIf(String::isNotBlank)?.let { return it }
    if (!stepLimitReached) return currentText
    return if (currentText.isBlank()) {
        AGENT_STEP_LIMIT_MESSAGE
    } else {
        "$currentText\n\n$AGENT_STEP_LIMIT_MESSAGE"
    }
}

/**
 * Text of the most recent user turn, or `null` when there is none.
 *
 * Used to let a follow-up ("again", "for him", "and tomorrow?") inherit the previous
 * request's capability instead of asking the user to restate it.
 */
internal fun lastUserText(history: List<AgentMessage>): String? =
    history.asReversed()
        .firstOrNull { it.role == MessageRole.USER }
        ?.parts
        ?.filterIsInstance<AgentPart.Text>()
        ?.joinToString("\n") { it.text }
        ?.trim()
        ?.takeIf(String::isNotEmpty)

/**
 * Bridges the AI service and the Compose UI.
 *
 * The system prompt is built from [Instructions] and a one-time phone sensor
 * snapshot for the current request. Tool definitions, conversation history,
 * and the user's message travel separately to the AI service.
 *
 * Existing behavior preserved:
 *  - the API key comes from the active provider's PIN-unlocked saved credentials,
 *  - every failure is caught and translated into a readable error bubble,
 *  - tool progress is surfaced through agent events into
 *    [busyStatus] so the UI can show what the assistant is doing right now,
 *  - in-flight requests can be canceled with [cancelCurrent].
 */
class AssistantViewModel(
    context: Context,
) : ViewModel() {

    private val appContext = context.applicationContext
    private val assistantApi = AssistantApiService(appContext)
    private val chatHistory = SqliteChatDatabase.getInstance(appContext)
    private val chatHistorySync = SupabaseChatHistoryStore()
    private val apiKeyStorage = ApiKeyStorage(appContext)
    private val sensitiveContentSettingsStorage = SensitiveContentSettingsStorage(appContext)
    private val authService = SupabaseAuthService()
    private val apiKeySync = SupabaseApiKeyStore()
    private val modelHistory = mutableListOf<AgentMessage>()
    private val accountStorage = AccountSettingsStorage(appContext)
    private val assistantSettingsStorage = AssistantSettingsStorage(appContext)
    private var activeLanguage: AssistantLanguage = assistantSettingsStorage.getLanguage()
    /** Runs every registered [ToolManagement] against application-scoped dependencies. */
    private val toolManager = ToolManager(appContext)

    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    /** Null = idle; non-null = a one-line "what is happening right now" status. */
    private val _busyStatus = MutableStateFlow<String?>(null)
    val busyStatus: StateFlow<String?> = _busyStatus.asStateFlow()

    /** True while the current turn is paused on a tool that needs the user's approval. */
    private val _awaitingApproval = MutableStateFlow(false)
    val awaitingApproval: StateFlow<Boolean> = _awaitingApproval.asStateFlow()

    /** Persisted conversation summaries, newest first, for the Recent tab. */
    val chatSessions: StateFlow<List<ChatSession>> = chatHistory.observeSessions()

    private var pendingAgentRun: PendingAgentRun? = null
    private val sessionMoods = mutableListOf<String>()
    private val _currentSessionMood = MutableStateFlow<String?>(null)
    val currentSessionMood: StateFlow<String?> = _currentSessionMood.asStateFlow()

    /**
     * The video the user asked to watch, or null when no popup should be open.
     *
     * Exposed straight from [VideoPlaybackController] rather than mirrored into
     * a local flow, so the tool's hand-off and the screen's observer can never
     * disagree about what is pending.
     */
    val pendingVideo: StateFlow<VideoPlaybackController.Request?> =
        VideoPlaybackController.request

    /** Closes the video popup and clears the pending request. */
    fun dismissVideo() {
        VideoPlaybackController.clear()
    }

    private val _reduceSensitiveContent = MutableStateFlow(
        sensitiveContentSettingsStorage.getReduceSensitiveContent(authService.currentUser()?.uid)
    )

    private var currentJob: Job? = null
    private var nextId = 0L
    private var chatGeneration = 0L

    /**
     * Identifier grouping persisted messages into one conversation.
     *
     * Rotated by [newChat] so the previous conversation stays intact in Recent
     * instead of being appended to.
     */
    private var sessionId: String = newSessionId()
    private var activeApiKey: String? = null
    private var activeProvider = AssistantProvider.GEMINI
    private var activeModelId = AssistantProvider.GEMINI.info.fallbackModelId
    private var activeProviderBaseUrl: String? = null

    init { refreshSettings() }

    private suspend fun buildInstructions(): String {
        val configuredCharacter = assistantSettingsStorage.getCharacter()
        val baseCharacter = configuredCharacter.preset
        val selectedGender = accountStorage.getGender()
        val configuredRelationship = assistantSettingsStorage.getRelationship()
        val user = User(
            username = accountStorage.getUserName().takeIf(String::isNotBlank),
            gender = selectedGender.label.takeUnless { selectedGender == Gender.UNSPECIFIED },
            email = accountStorage.getEmail().takeIf(String::isNotBlank),
            phoneNumber = accountStorage.getPhoneNumber().takeIf(String::isNotBlank),
        )
        val character = baseCharacter.copy(
            language = activeLanguage.label,
            supportedLanguages = AssistantLanguage.entries.map { it.label },
            relationship = "${configuredRelationship.title}: ${configuredRelationship.description}",
            currentMood = _currentSessionMood.value ?: baseCharacter.currentMood,
            supportedMoods = assistantMoods,
            contentMode = com.naira.assistant.core.prompt.character.util.ContentMode.forRelationship(
                isRomantic = configuredRelationship.isRomantic,
                isMature = configuredRelationship.isMature,
            ),
        )
        return Instructions(
            character = character,
            user = user,
        ).build()
    }

    /**
     * Builds the compact skill catalog for the next turn, or an empty string when skills are off.
     *
     * Only names and descriptions enter the prompt; change takes effect from the next turn, and a
     * failed read costs the turn its extra guidance, never the reply.
     */
    private suspend fun skillCatalogForTurn(): String {
        if (!SkillOffer.isEnabled(appContext)) return ""
        return try {
            val availableTools = ToolManager.definitionNames(appContext)
            val userId = authService.currentUser()?.uid
            withContext(Dispatchers.IO) { SkillManager(appContext, userId).catalog(availableTools) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Exception) {
            Log.w(TAG, "Couldn't load skills catalog", t)
            ""
        }
    }

    /**
     * Loads the saved Markdown memory category files for the next turn, or an empty string when
     * memory is switched off. A failed read costs the turn its extra context, never the reply.
     */
    private suspend fun memoryForTurn(): String {
        if (!MemoryOffer.isEnabled(appContext)) return ""
        return try {
            val userId = authService.currentUser()?.uid
            withContext(Dispatchers.IO) { MemoryManager(appContext, userId).promptMemory() }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Exception) {
            Log.w(TAG, "Couldn't load memory files", t)
            ""
        }
    }

    /** Reload the cloud-backed assistant language when returning from settings. */
    fun refreshAssistantIdentity() {
        activeLanguage = assistantSettingsStorage.getLanguage()
        val userId = authService.currentUser()?.uid
        _reduceSensitiveContent.value =
            sensitiveContentSettingsStorage.getReduceSensitiveContent(userId)
    }

    /** Reload cloud language and saved API key when returning from settings. */
    fun refreshSettings() {
        refreshAssistantIdentity()
        refreshApiKey()
    }

    // ------------------------------------------------------------ Gemini Live bridge

    /**
     * API key for the Gemini Live session.
     *
     * Live always runs on Gemini regardless of the selected chat provider, so this reads
     * the Gemini credential explicitly instead of [activeApiKey]; the local cache is the
     * fast path and the cloud copy is the fallback for a fresh install.
     */
    suspend fun liveApiKey(): String? {
        authService.awaitInitialization()
        val userId = authService.currentUser()?.uid ?: return null
        apiKeyStorage.getApiKey(AssistantProvider.GEMINI.name, userId)
            ?.takeIf(String::isNotBlank)
            ?.let { return it.trim() }
        val cloudKey = runCatching { apiKeySync.fetchAll() }
            .getOrNull()
            ?.get(AssistantProvider.GEMINI)
            ?.takeIf(String::isNotBlank)
            ?: return null
        if (authService.currentUser()?.uid == userId) {
            apiKeyStorage.saveApiKey(AssistantProvider.GEMINI.name, userId, cloudKey)
        }
        return cloudKey.trim()
    }

    /** System instruction for the live session, identical to the text pipeline's. */
    suspend fun liveInstructions(): String {
        activeLanguage = assistantSettingsStorage.getLanguage()
        return buildInstructions()
            .withSkillCatalog(skillCatalogForTurn())
            .withMemoryContext(memoryForTurn())
    }

    /**
     * Function declarations advertised to the live model.
     *
     * Both text and live pipelines declare concrete tools directly. Keep each tool's schema
     * and execution path identical.
     */
    fun liveFunctionDeclarations(): List<GeminiLiveFunctionDeclaration> =
        VoiceSessionFactory.liveFunctionDeclarations(ToolManager.definitionsFor(appContext))

    /**
     * Executes one live-session tool call.
     *
     * Reuses [ToolManager], so validation, screen/random-picture handling and
     * permission policy are exactly the same as the text path. One thing a voice session
     * cannot do is pause for the user's on-screen approval, so actions that need one are
     * refused there instead of running unapproved.
     */
    suspend fun executeLiveTool(name: String, args: JsonObject): JsonObject =
        liveToolManager.execute(name, args).response

    private val liveToolManager: ToolManager by lazy {
        ToolManager(
            context = appContext,
            executeSpecialists = {
                ToolExecutionResult(
                    text = buildJsonObject {
                        put(
                            "error",
                            "Specialist delegation is not available in a live voice session.",
                        )
                    }.toString(),
                    isError = true,
                )
            },
            approvalsEnabled = false,
        )
    }

    /**
     * Shows a live-session turn in the chat transcript.
     *
     * A live session is its own conversation, so its turns are not part of the text
     * model's history ([modelHistory]) — recording them here keeps the visible chat
     * honest without teaching the text model about audio it never saw.
     */
    fun recordLiveTurn(userText: String, assistantText: String) {
        val question = userText.trim()
        val reply = assistantText.trim()
        if (question.isEmpty() && reply.isEmpty()) return
        _messages.update { current ->
            buildList {
                addAll(current)
                if (question.isNotEmpty()) {
                    add(UiMessage(nextMessageId(), question, isUser = true))
                }
                if (reply.isNotEmpty()) {
                    add(
                        UiMessage(
                            id = nextMessageId(),
                            text = reply,
                            isUser = false,
                            isAssistantReply = true,
                        ),
                    )
                }
            }
        }
    }

    /** Reload the saved key after returning from provider settings. */
    fun refreshApiKey() {
        viewModelScope.launch {
            try {
                reloadProviderSettings(syncCloud = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AssistantViewModel", "Failed to refresh saved provider settings", e)
            }
        }
    }

    private fun loadLocalProviderSettings(userId: String?) {
        activeProvider = apiKeyStorage.getSelectedProvider(userId)
            .takeIf { it != AssistantProvider.CUSTOM }
            ?: AssistantProvider.GEMINI
        activeProviderBaseUrl = when (activeProvider.info.baseUrlPolicy) {
            AssistantProviderBaseUrlPolicy.NONE,
            AssistantProviderBaseUrlPolicy.FIXED -> activeProvider.info.defaultBaseUrl
            AssistantProviderBaseUrlPolicy.OPTIONAL_OVERRIDE -> when (activeProvider) {
                AssistantProvider.OPENROUTER -> apiKeyStorage.getOpenRouterBaseUrl(userId)
                else -> activeProvider.info.defaultBaseUrl
            }
            AssistantProviderBaseUrlPolicy.REQUIRED -> activeProvider.info.defaultBaseUrl
        }
        activeModelId = resolveAssistantModelId(activeProvider, null)
        val savedKey = userId
            ?.let { apiKeyStorage.getApiKey(activeProvider.name, it) }
            .orEmpty()
            .trim()
        activeApiKey = savedKey.takeIf { it.isNotEmpty() }
    }

    /**
     * The cloud (`user_provider_keys`) is the source of truth for API keys:
     * pull keys saved on other devices into the local cache, then reload.
     */
    private suspend fun reloadProviderSettings(syncCloud: Boolean): String? {
        authService.awaitInitialization()
        val userId = authService.currentUser()?.uid
        loadLocalProviderSettings(userId)
        if (userId != null && (syncCloud || activeApiKey.isNullOrBlank())) {
            pullCloudApiKeys(userId)
            loadLocalProviderSettings(userId)
        }
        return userId
    }

    private suspend fun pullCloudApiKeys(userId: String) {
        val cloudKeys = apiKeySync.fetchAll()
        if (authService.currentUser()?.uid != userId) return
        for ((provider, key) in cloudKeys) {
            if (apiKeyStorage.getApiKey(provider.name, userId) != key) {
                apiKeyStorage.saveApiKey(provider.name, userId, key)
            }
        }
    }

    /** Non-streaming, text-only variant. */
    fun sendMessage(message: String) = runChat(message, streaming = false)

    /**
     * Streaming variant — the assistant bubble grows in real time. Attach
     * [imageUri] (content:// or file://) to make the message multimodal: the
     * model sees the picture (image → text) and can transform it through the
     * generate_image tool when the request is an edit (image → image).
     */
    fun sendMessageStream(message: String, imageUri: String? = null) =
        runChat(message, streaming = true, imageUri = imageUri)

    /** Aborts the in-flight request (safe to call when idle). */
    fun cancelCurrent() {
        currentJob?.cancel()
    }

    fun setReduceSensitiveContent(enabled: Boolean) {
        val userId = authService.currentUser()?.uid
        sensitiveContentSettingsStorage.setReduceSensitiveContent(userId, enabled)
        _reduceSensitiveContent.value = enabled
    }

    /** Wipes the conversation and the Gemini turn history. */
    fun newChat() {
        chatGeneration++
        currentJob?.cancel()
        pendingAgentRun = null
        _awaitingApproval.value = false
        modelHistory.clear()
        sessionMoods.clear()
        _currentSessionMood.value = null
        _messages.value = emptyList()
        _busyStatus.value = null
        // Start a new conversation bucket so this one is preserved in Recent.
        sessionId = newSessionId()
    }

    /** Releases API resources if the process-scoped owner explicitly disposes this ViewModel. */
    fun dispose() {
        assistantApi.close()
        activeApiKey = null
        pendingAgentRun = null
        _awaitingApproval.value = false
    }

    override fun onCleared() {
        assistantApi.close()
    }

    // ----------------------------------------------------------------- internals

    private fun runChat(message: String, streaming: Boolean, imageUri: String? = null) {
        if (message.isBlank() && imageUri == null) return
        if (_busyStatus.value != null || _awaitingApproval.value) return

        val userId = nextMessageId()
        _messages.update { it + UiMessage(userId, message, isUser = true, imageUri = imageUri) }

        val assistantId = nextMessageId()
        if (streaming) _messages.update { it + UiMessage(assistantId, "", isUser = false) }

        _busyStatus.value = "Thinking..."
        val requestGeneration = chatGeneration
        currentJob = viewModelScope.launch {
            var provider = activeProvider
            try {
                val accountUserId = reloadProviderSettings(syncCloud = false)
                provider = activeProvider
                val modelId = activeModelId
                val apiKey = activeApiKey
                val reasoningLevel = AssistantThinkingMode.OFF.toReasoningLevel()
                if (apiKey.isNullOrBlank()) {
                    val message = when {
                        accountUserId == null ->
                            "Sign in to use your saved ${provider.displayName} API key."
                        else ->
                            "Add a ${provider.displayName} API key in Settings → Providers & API Keys → API Keys."
                    }
                    throw IllegalStateException(message)
                }
                if (modelId.isBlank()) {
                    throw IllegalStateException(
                        "Set an OpenRouter model ID in Settings → Providers & API Keys → OpenRouter model."
                    )
                }

                var attachedImage: InlineImage.Loaded? = null
                if (imageUri != null) {
                    attachedImage = withContext(Dispatchers.IO) {
                        InlineImage.load(appContext, imageUri.toUri())
                    }
                    if (requestGeneration != chatGeneration) return@launch
                }

                val userParts = buildList {
                    if (message.isNotBlank()) add(AgentPart.Text(message))
                    attachedImage?.let { image ->
                        add(AgentPart.Image("data:${image.mimeType};base64,${image.base64()}"))
                    }
                }
                val userTurn = AgentMessage(role = MessageRole.USER, parts = userParts)
                val requestHistory = modelHistory.toList() + userTurn
                collectAgentRun(
                    AgentRunContext(
                        userId = userId,
                        assistantId = assistantId,
                        requestHistory = requestHistory,
                        provider = provider,
                        modelId = modelId,
                        providerBaseUrl = activeProviderBaseUrl,
                        apiKey = apiKey,
                        reasoningLevel = reasoningLevel,
                        streaming = streaming,
                        requestGeneration = requestGeneration,
                        attachedImage = attachedImage,
                        resolvedRequest = IntentResolver.resolve(
                            current = message,
                            previousUserTurn = lastUserText(modelHistory),
                        ),
                    )
                )
            } catch (e: CancellationException) {
                if (streaming) markCancelled(assistantId)
                restoreInterruptedApproval(assistantId)
                throw e
            } catch (t: Exception) {
                restoreInterruptedApproval(assistantId)
                if (requestGeneration == chatGeneration) showError(assistantId, streaming, t, provider)
            } finally {
                if (requestGeneration == chatGeneration) {
                    // A turn paused on approval is persisted once its resumed run finishes.
                    if (pendingAgentRun?.context?.assistantId != assistantId) {
                        persistTurn(userId, assistantId)
                    }
                    _busyStatus.value = null
                    currentJob = null
                }
            }
        }
    }

    /**
     * Applies the user's decision for a tool call that paused the run.
     *
     * The paused assistant message is resumed as-is so the agent continues with the approved
     * action (or an explicit denial error) instead of losing the work already done this turn.
     */
    fun resolveToolApproval(assistantId: Long, toolCallId: String, approved: Boolean) {
        if (_busyStatus.value != null) return
        val pending = pendingAgentRun ?: return
        if (pending.context.assistantId != assistantId) return

        var changed = false
        val updated = pending.assistantMessage.copy(
            parts = pending.assistantMessage.parts.map { part ->
                if (part is AgentPart.Tool &&
                    part.toolCallId == toolCallId &&
                    part.approvalState is ToolApprovalState.Pending
                ) {
                    changed = true
                    part.copy(
                        approvalState = if (approved) {
                            ToolApprovalState.Approved
                        } else {
                            ToolApprovalState.Denied("Denied by user")
                        },
                    )
                } else {
                    part
                }
            },
        )
        if (!changed) return

        pendingAgentRun = pending.copy(assistantMessage = updated)
        _busyStatus.value = if (approved) "Resuming approved action..." else "Applying your decision..."
        if (updated.getTools().none { it.isPending }) _awaitingApproval.value = false
        if (pending.context.requestGeneration == chatGeneration) {
            renderUiToolCalls(
                context = pending.context,
                toolCalls = updated.getTools().toUiToolCalls(),
                decoded = runCatching {
                    decodeAssistantTurn(updated.toText(), isFinal = false)
                }.getOrNull(),
                stepLimitReached = false,
            )
        }
        currentJob = viewModelScope.launch {
            val requestGeneration = pending.context.requestGeneration
            try {
                collectAgentRun(pending.context, updated)
            } catch (e: CancellationException) {
                if (requestGeneration == chatGeneration) {
                    markCancelled(assistantId)
                    restoreInterruptedApproval(assistantId)
                }
                throw e
            } catch (t: Exception) {
                if (requestGeneration == chatGeneration) {
                    restoreInterruptedApproval(assistantId)
                    showError(assistantId, pending.context.streaming, t, pending.context.provider)
                }
            } finally {
                if (requestGeneration == chatGeneration) {
                    if (pendingAgentRun?.context?.assistantId != assistantId) {
                        persistTurn(pending.context.userId, assistantId)
                    }
                    _busyStatus.value = null
                    currentJob = null
                }
            }
        }
    }

    /**
     * Returns an interrupted approval run to its paused state.
     *
     * A tool marked Approved that never finished executing goes back to Pending so the user can
     * try again; a run whose approval was already consumed is closed normally.
     */
    private fun restoreInterruptedApproval(assistantId: Long) {
        val pending = pendingAgentRun ?: return
        if (pending.context.assistantId != assistantId) return
        val restored = pending.assistantMessage.copy(
            parts = pending.assistantMessage.parts.map { part ->
                if (part is AgentPart.Tool &&
                    !part.isExecuted &&
                    part.approvalState == ToolApprovalState.Approved
                ) {
                    part.copy(
                        approvalState = ToolApprovalState.Pending,
                        startedAt = null,
                        finishedAt = null,
                    )
                } else {
                    part
                }
            },
        )
        pendingAgentRun = PendingAgentRun(pending.context, restored)
        val stillAwaitingApproval = restored.getTools().any {
            it.approvalState is ToolApprovalState.Pending
        }
        if (stillAwaitingApproval) {
            _awaitingApproval.value = true
        } else {
            _awaitingApproval.value = false
            modelHistory.clear()
            modelHistory += compactConversationHistory(pending.context.requestHistory + restored)
            pendingAgentRun = null
        }
        if (pending.context.requestGeneration == chatGeneration) {
            renderUiToolCalls(
                context = pending.context,
                toolCalls = restored.getTools().toUiToolCalls(),
                decoded = runCatching {
                    decodeAssistantTurn(restored.toText(), isFinal = false)
                }.getOrNull(),
                stepLimitReached = false,
            )
        }
    }

    /**
     * Stores the finished turn in the Recent history.
     *
     * Reads the bubbles back out of [_messages] rather than the local variables
     * so the persisted text is exactly what the user sees — including the
     * friendly error text and the "(cancelled)" marker. A turn with no text at
     * all is skipped by the repository.
     */
    private suspend fun persistTurn(userId: Long, assistantId: Long) {
        val turn = _messages.value.filter { it.id == userId || it.id == assistantId }
        if (turn.isEmpty()) return
        val messages = turn.mapNotNull { bubble ->
            val text = bubble.text.trim()
            if (text.isEmpty()) return@mapNotNull null
            ChatMessage(
                sessionId = sessionId,
                author = if (bubble.isUser) ChatAuthor.USER else ChatAuthor.ASSISTANT,
                text = text,
            )
        }
        if (messages.isEmpty()) return
        try {
            chatHistory.append(sessionId, messages)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Exception) {
            // History is a convenience, never a reason to fail the chat turn.
            Log.w(TAG, "Couldn't persist chat history", t)
        }
        try {
            chatHistorySync.append(sessionId, messages)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Exception) {
            Log.e(TAG, "Couldn't sync chat history to Supabase (${t.javaClass.simpleName})")
        }
    }

    /**
     * Restores a saved conversation into the live chat UI.
     *
     * Only text bubbles are restored: attachment grants do not survive, and
     * replaying tool calls would repeat their side effects. Continues the same
     * session id so follow-up turns append to the restored conversation.
     */
    fun openSession(id: String) {
        if (id.isBlank() || id == sessionId && _messages.value.isNotEmpty()) return
        chatGeneration++
        currentJob?.cancel()
        pendingAgentRun = null
        _awaitingApproval.value = false
        _busyStatus.value = null
        viewModelScope.launch {
            val stored = try {
                chatHistory.getSession(id)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                Log.w(TAG, "Couldn't open chat history", t)
                return@launch
            }
            if (stored.isEmpty()) return@launch
            // The user may have started typing in the meantime; don't clobber it.
            if (_busyStatus.value != null) return@launch
            sessionId = id
            modelHistory.clear()
            sessionMoods.clear()
            _currentSessionMood.value = null
            _messages.value = stored.map { message ->
                UiMessage(
                    id = nextMessageId(),
                    text = message.text,
                    isUser = message.author == ChatAuthor.USER,
                    isAssistantReply = message.author == ChatAuthor.ASSISTANT,
                )
            }
        }
    }

    /** Deletes a saved conversation locally and from the cloud mirror. */
    fun deleteSession(id: String) {
        if (id.isBlank()) return
        if (id == sessionId) newChat()
        viewModelScope.launch {
            try {
                chatHistory.deleteSession(id)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                Log.w(TAG, "Couldn't delete chat history", t)
            }
            try {
                chatHistorySync.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Exception) {
                Log.w(TAG, "Couldn't delete cloud chat history", t)
            }
        }
    }

    private fun newSessionId(): String = UUID.randomUUID().toString()

    private suspend fun collectAgentRun(
        context: AgentRunContext,
        resumeMessage: AgentMessage? = null,
    ) {
        var finishedMessage: AgentMessage? = null
        var finishedReason: AgentFinishReason? = null
        val completedSpecialists = AtomicInteger()
        var delegatedSpecialists = 0
        val requestHistory = context.requestHistory
        if (resumeMessage != null) pendingAgentRun = PendingAgentRun(context, resumeMessage)

        val runToolManager = ToolManager(
            context = appContext,
            executeSpecialists = { args ->
                val delegation = AgentOrchestrator.parseRequest(args)
                if (!AgentOrchestrator.canReserveSpecialists(
                        alreadyUsed = delegatedSpecialists,
                        requested = delegation.tasks.size,
                    )
                ) {
                    ToolExecutionResult(
                        text = buildJsonObject {
                            put(
                                "error",
                                "This assistant run has reached its limit of " +
                                        "${AgentOrchestrator.MAX_SPECIALISTS_PER_RUN} specialist tasks.",
                            )
                        }.toString(),
                        isError = true,
                    )
                } else {
                    delegatedSpecialists += delegation.tasks.size
                    val result = assistantApi.runSpecialists(
                        apiKey = context.apiKey,
                        messages = requestHistory,
                        tasks = delegation,
                        provider = context.provider,
                        modelId = context.modelId,
                        reasoningLevel = context.reasoningLevel,
                        providerBaseUrl = context.providerBaseUrl,
                        onProgress = { progress: DelegationProgress ->
                            if (context.requestGeneration == chatGeneration) {
                                val completed = if (progress.completed) {
                                    completedSpecialists.incrementAndGet()
                                } else {
                                    completedSpecialists.get()
                                }
                                val verb = when {
                                    !progress.completed -> "working"
                                    progress.error -> "failed"
                                    else -> "finished"
                                }
                                _busyStatus.value =
                                    "${progress.role.displayName} $verb " +
                                            "($completed/${delegation.tasks.size})"
                            }
                        },
                    )
                    ToolExecutionResult(
                        text = result.toString(),
                        response = result,
                    )
                }
            },
        )
        val executeTool: suspend (String, JsonObject) -> ToolExecutionResult = { name, args ->
            runToolManager.execute(name, args)
        }

        assistantApi.streamChat(
            apiKey = context.apiKey,
            messages = requestHistory + listOfNotNull(resumeMessage),
            systemPrompt = buildInstructions(),
            toolDefinitions = ToolManager.definitionsFor(appContext),
            executeTool = executeTool,
            streaming = context.streaming,
            provider = context.provider,
            modelId = context.modelId,
            reasoningLevel = context.reasoningLevel,
            providerBaseUrl = context.providerBaseUrl,
            resolvedRequest = context.resolvedRequest,
            memoryContext = memoryForTurn(),
            skillCatalog = skillCatalogForTurn(),
            unavailableToolGuidance = ToolManager.unavailableToolGuidance(appContext),
        ).collect { event ->
            val assistantMessage = when (event) {
                is AgentEvent.MessageUpdated -> event.message
                is AgentEvent.Finished -> event.message
                is AgentEvent.Retrying -> null
            } ?: return@collect

            if (event is AgentEvent.Finished) {
                finishedMessage = assistantMessage
                finishedReason = event.reason
            }
            // Only a completed turn must contain a readable reply. A run that paused for tool
            // approval or hit the step limit legitimately ends on tool calls without text.
            val completed = event is AgentEvent.Finished &&
                event.reason == AgentFinishReason.Completed
            val decoded = decodeAssistantTurn(
                raw = assistantMessage.toText(),
                isFinal = completed,
            )
            if (completed && context.requestGeneration == chatGeneration) {
                decoded?.mood?.let { mood ->
                    sessionMoods += mood
                    _currentSessionMood.value = mostFrequentAssistantMood(sessionMoods)
                }
            }

            // Parsed once per streamed chunk instead of once per tool part.
            val toolCalls = assistantMessage.getTools()
            for (tool in toolCalls) {
                val output = tool.output.filterIsInstance<AgentPart.Text>()
                    .firstOrNull()?.text.orEmpty()
                val response = runCatching { Json.parseToJsonElement(output).jsonObject }.getOrNull()
                // Sandbox results use Agora's envelope, whose `error` is the literal code
                // "error"; the sentence the user needs is in `message`.
                val toolError = response?.get("error")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it != "error" }
                    ?: response?.takeIf { it.containsKey("error") }
                        ?.get("message")?.jsonPrimitive?.contentOrNull
                    ?: output.takeIf { it.startsWith("Error:") }?.removePrefix("Error:")?.trim()
                if (!toolError.isNullOrBlank() && context.requestGeneration == chatGeneration) {
                    _busyStatus.value = "Tool ${tool.toolName} failed: $toolError"
                }
                val imageUri = response?.get("image_uri")?.jsonPrimitive?.contentOrNull
                if (imageUri != null) {
                    if (tool.toolName == "generate_image") {
                        context.generatedImageUri = imageUri
                        context.generatedImageSavedTo = response["saved_to"]?.jsonPrimitive?.contentOrNull
                    } else if (tool.toolName == "capture_screen") {
                        context.generatedImageUri = imageUri
                        context.generatedImageSavedTo = null
                    }
                }
                if (!tool.isExecuted &&
                    tool.approvalState !is ToolApprovalState.Pending &&
                    context.requestGeneration == chatGeneration
                ) {
                    _busyStatus.value = "Running tool: ${tool.toolName}..."
                }
            }

            if (context.requestGeneration == chatGeneration) {
                renderUiToolCalls(
                    context = context,
                    toolCalls = toolCalls.toUiToolCalls(),
                    decoded = decoded,
                    stepLimitReached = event is AgentEvent.Finished &&
                        event.reason == AgentFinishReason.StepLimitReached,
                )
                if (pendingAgentRun?.context?.assistantId == context.assistantId) {
                    pendingAgentRun = PendingAgentRun(context, assistantMessage)
                }
            }
        }

        val finalMessage = finishedMessage ?: return
        if (context.requestGeneration != chatGeneration) return
        if (finishedReason is AgentFinishReason.AwaitingApproval) {
            pendingAgentRun = PendingAgentRun(context, finalMessage)
            _awaitingApproval.value = true
        } else {
            pendingAgentRun = null
            _awaitingApproval.value = false
            modelHistory.clear()
            modelHistory += compactConversationHistory(context.requestHistory + finalMessage)
        }
    }

    private fun renderUiToolCalls(
        context: AgentRunContext,
        toolCalls: List<UiToolCall>,
        decoded: AssistantResponse?,
        stepLimitReached: Boolean,
    ) {
        _messages.update { current ->
            var found = false
            val updated = current.map { item ->
                if (item.id != context.assistantId) {
                    item
                } else {
                    found = true
                    item.copy(
                        text = assistantResponseText(decoded?.response, item.text, stepLimitReached),
                        imageUri = context.generatedImageUri ?: item.imageUri,
                        imageSavedTo = context.generatedImageSavedTo ?: item.imageSavedTo,
                        toolCalls = toolCalls,
                        isAssistantReply = decoded?.response?.isNotBlank() == true,
                    )
                }
            }
            if (found) updated else updated + UiMessage(
                id = context.assistantId,
                text = assistantResponseText(decoded?.response, "", stepLimitReached),
                isUser = false,
                imageUri = context.generatedImageUri,
                imageSavedTo = context.generatedImageSavedTo,
                toolCalls = toolCalls,
                isAssistantReply = decoded?.response?.isNotBlank() == true,
            )
        }
    }

    private fun showError(
        assistantId: Long,
        streaming: Boolean,
        t: Throwable,
        provider: AssistantProvider,
    ) {
        val text = friendlyMessage(t, provider)
        _messages.update { list ->
            val existing = list.firstOrNull { it.id == assistantId }
            if (existing == null) {
                // Non-streaming: turn the reserved id into an error bubble.
                list + UiMessage(assistantId, text, isUser = false, isError = true, isAssistantReply = true)
            } else {
                // Streaming: keep any partial answer and append the failure.
                list.map {
                    if (it.id != assistantId) it
                    else it.copy(
                        text = if (it.text.isBlank()) text else it.text + "\n\n" + text,
                        isError = true,
                        // The voice loop must hear the failure text, not the
                        // placeholder it was streaming into.
                        isAssistantReply = true,
                    )
                }
            }
        }
    }

    private fun markCancelled(id: Long) {
        _messages.update { list ->
            list.map {
                if (it.id != id) it
                else it.copy(
                    text = if (it.text.isBlank()) "(cancelled)" else it.text + " (cancelled)",
                    isAssistantReply = true,
                )
            }
        }
    }

    private fun nextMessageId(): Long = nextId++

    private fun friendlyMessage(t: Throwable, provider: AssistantProvider): String =
        assistantErrorText(t, provider)

    private companion object {
        const val TAG = "AssistantViewModel"
    }
}
