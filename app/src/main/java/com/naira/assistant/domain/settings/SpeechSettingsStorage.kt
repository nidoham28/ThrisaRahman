package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore


enum class AssistantVoice(
    val label: String,
    val geminiVoiceName: String,
    val geminiVoiceNames: List<String>,
) {
    FEMALE("Female", "Leda", listOf(
        "Achernar", "Aoede", "Autonoe", "Callirrhoe", "Despina", "Erinome", "Gacrux",
        "Kore", "Laomedeia", "Leda", "Pulcherrima", "Sulafat", "Vindemiatrix", "Zephyr",
    )),
    MALE("Male", "Puck", listOf(
        "Achird", "Algenib", "Algieba", "Alnilam", "Charon", "Enceladus", "Fenrir",
        "Iapetus", "Orus", "Puck", "Rasalgethi", "Sadachbia", "Sadaltager", "Schedar",
        "Umbriel", "Zubenelgenubi",
    ));

    companion object {
        /** Case-insensitive so cloud rows written in any casing resolve; unknown falls back to [FEMALE]. */
        fun fromStorageValue(value: String?): AssistantVoice =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: FEMALE
    }
}

/** Local SQLite-backed speech engine and voice preferences. */
class SpeechSettingsStorage(context: Context) {
    private val assistantSettingsStorage = AssistantSettingsStorage(context.applicationContext)
    private val store = LocalSettingsStore(context.applicationContext, "speech_settings")

    fun getEngine(): String {
        val stored = store.getString(KEY_ENGINE, DEFAULT_ENGINE) ?: DEFAULT_ENGINE
        return if (stored !in VALID_ENGINES) DEFAULT_ENGINE else stored
    }

    fun setEngine(engine: String) {
        val cleaned = if (engine in VALID_ENGINES) engine else DEFAULT_ENGINE
        store.putString(KEY_ENGINE, cleaned)
    }

    fun getCharacter(): AssistantCharacter = assistantSettingsStorage.getCharacter()

    fun getGeminiTtsModel(): String = store.getString(KEY_GEMINI_TTS_MODEL, DEFAULT_GEMINI_TTS_MODEL)
        ?.trim()?.takeIf(String::isNotEmpty) ?: DEFAULT_GEMINI_TTS_MODEL

    fun setGeminiTtsModel(value: String) {
        store.putString(KEY_GEMINI_TTS_MODEL, value.trim())
    }

    fun getGeminiTtsVoice(): String = getGeminiTtsVoice(getCharacter())

    fun setGeminiTtsVoice(value: String) {
        store.putString(KEY_GEMINI_TTS_VOICE, value.trim())
    }

    fun getGeminiTtsVoice(character: AssistantCharacter): String {
        val choices = character.voice.localVoiceGender.geminiVoiceNames
        val saved = store.getString(KEY_GEMINI_TTS_VOICE, null)?.trim()
        return saved?.takeIf { it in choices } ?: character.voice.geminiVoiceName
    }

    // ---- Gemini Live (speech-to-speech) ----

    /** True when voice conversations run on Gemini Live instead of STT → LLM → TTS. */
    fun isLiveVoiceEnabled(): Boolean = store.getBoolean(KEY_LIVE_ENABLED, false)

    fun setLiveVoiceEnabled(enabled: Boolean) {
        store.putBoolean(KEY_LIVE_ENABLED, enabled)
    }

    /** Live model id; falls back to the default so a blank value never reaches the wire. */
    fun getLiveModel(): String = store.getString(KEY_LIVE_MODEL, DEFAULT_LIVE_MODEL)
        ?.trim()?.takeIf(String::isNotEmpty) ?: DEFAULT_LIVE_MODEL

    fun setLiveModel(value: String) {
        val cleaned = value.trim().takeIf(String::isNotEmpty) ?: DEFAULT_LIVE_MODEL
        store.putString(KEY_LIVE_MODEL, cleaned)
    }

    /** Live voice name; blank means "let the API use its default voice". */
    fun getLiveVoice(): String = store.getString(KEY_LIVE_VOICE, DEFAULT_LIVE_VOICE)
        ?.trim()?.takeIf(String::isNotEmpty) ?: DEFAULT_LIVE_VOICE

    fun setLiveVoice(value: String) {
        val cleaned = value.trim().takeIf(String::isNotEmpty) ?: DEFAULT_LIVE_VOICE
        store.putString(KEY_LIVE_VOICE, cleaned)
    }

    private companion object {
        const val KEY_GEMINI_TTS_MODEL = "gemini_tts_model"
        const val KEY_GEMINI_TTS_VOICE = "gemini_tts_voice"
        const val KEY_ENGINE = "speech_engine"
        const val KEY_LIVE_ENABLED = "gemini_live_enabled"
        const val KEY_LIVE_MODEL = "gemini_live_model"
        const val KEY_LIVE_VOICE = "gemini_live_voice"
        const val DEFAULT_GEMINI_TTS_MODEL = "gemini-2.5-flash-preview-tts"
        const val DEFAULT_GEMINI_TTS_VOICE = "Leda"
        const val DEFAULT_LIVE_MODEL = "gemini-3.8-live"
        const val DEFAULT_LIVE_VOICE = "Aoede"
        const val DEFAULT_ENGINE = "NEKO"
        private val VALID_ENGINES = setOf("NEKO", "ADVANCED")
    }
}
