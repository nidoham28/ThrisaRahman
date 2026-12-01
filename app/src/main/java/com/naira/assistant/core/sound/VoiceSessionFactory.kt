package com.naira.assistant.core.sound

import android.content.Context
import android.util.Log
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
     * Declarations are capped because a Live session has a much smaller setup budget than
     * a text request and an oversized setup is rejected outright.
     */
    fun liveFunctionDeclarations(
        definitions: List<com.naira.assistant.core.tools.ToolDefinition>,
        limit: Int = MAX_LIVE_FUNCTIONS,
    ): List<GeminiLiveFunctionDeclaration> {
        // Silent truncation would make a device action mysteriously unavailable, so a
        // cut is always logged: it means the registry outgrew the live setup budget.
        if (definitions.size > limit) {
            Log.w(
                "GeminiLive",
                "Live declares $limit of ${definitions.size} tools; the setup budget was reached.",
            )
        }
        return definitions
            .asSequence()
            // The text pipeline's discovery indirection is unnecessary here: a Live
            // session declares concrete tools, so those meta-tools are not included.
            .filter { it.name.isNotBlank() && it.description.isNotBlank() }
            .take(limit)
            .map { definition ->
                GeminiLiveFunctionDeclaration(
                    name = definition.name,
                    description = definition.description,
                    parameters = GeminiSchemaSanitizer.sanitize(definition.parameters),
                )
            }
            .toList()
    }

    /** Headroom above the current registry size (66 tools) so nothing is dropped. */
    const val MAX_LIVE_FUNCTIONS = 96

    /** Keeps a Live model id usable even if a stored value is empty. */
    fun liveModelOrDefault(context: Context): String =
        SpeechSettingsStorage(context.applicationContext).getLiveModel()
            .ifBlank { GeminiLiveSpec.DEFAULT_MODEL }
}
