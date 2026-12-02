package com.naira.assistant.core.sound

import android.content.Context
import com.naira.assistant.core.sound.live.GeminiLiveFunctionDeclaration
import com.naira.assistant.core.sound.live.GeminiLiveSpec
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.domain.settings.SpeechSettingsStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonObject

/**
 * Chooses the speech pipeline for a session.
 *
 * The default is the existing [VoiceConversation] pipeline. When the user enables Gemini
 * Live in settings, voice sessions run on [GeminiLiveConversation] instead, which skips
 * the STT → LLM → TTS chain entirely.
 */
object VoiceSessionFactory {

    /** True when voice sessions should use the Gemini Live speech-to-speech model. */
    fun isLiveEnabled(context: Context): Boolean =
        SpeechSettingsStorage(context.applicationContext).isLiveVoiceEnabled()

    fun create(
        context: Context,
        chat: VoiceChatController,
        scope: CoroutineScope,
        language: String,
        apiKeyProvider: suspend () -> String?,
        instructionsProvider: suspend () -> String,
        functionDeclarations: () -> List<GeminiLiveFunctionDeclaration>,
        executeTool: suspend (FunctionCall) -> JsonObject,
        onUserTranscript: (String) -> Unit = {},
        onAssistantTranscript: (String) -> Unit = {},
    ): VoiceSessionController =
        if (isLiveEnabled(context)) {
            GeminiLiveConversation(
                context = context.applicationContext,
                scope = scope,
                apiKeyProvider = apiKeyProvider,
                instructionsProvider = instructionsProvider,
                functionDeclarations = functionDeclarations,
                executeTool = executeTool,
                onUserTranscript = onUserTranscript,
                onAssistantTranscript = onAssistantTranscript,
            )
        } else {
            VoiceConversation(
                context = context.applicationContext,
                chat = chat,
                scope = scope,
                language = language,
            )
        }

    /**
     * Converts app tool definitions into Live `functionDeclarations`.
     *
     * Gemini rejects several JSON Schema keywords, so only the portable subset is kept.
     * There is deliberately no cap: every registered tool is declared, because a tool that is
     * dropped here is a device action the live model can never call, with no visible error.
     */
    fun liveFunctionDeclarations(
        definitions: List<com.naira.assistant.core.tools.ToolDefinition>,
    ): List<GeminiLiveFunctionDeclaration> = definitions
        .asSequence()
        // The text pipeline's discovery indirection is unnecessary here: a Live
        // session declares concrete tools, so those meta-tools are not included.
        .filter { it.name.isNotBlank() && it.description.isNotBlank() }
        .map { definition ->
            GeminiLiveFunctionDeclaration(
                name = definition.name,
                description = definition.description,
                parameters = GeminiSchemaSanitizer.sanitize(definition.parameters),
            )
        }
        .toList()

    /** Keeps a Live model id usable even if a stored value is empty. */
    fun liveModelOrDefault(context: Context): String =
        SpeechSettingsStorage(context.applicationContext).getLiveModel()
            .ifBlank { GeminiLiveSpec.DEFAULT_MODEL }
}
