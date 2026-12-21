package com.naira.assistant.core.sound.live

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Wire constants for the Gemini Live API (`BidiGenerateContent`).
 *
 * Values follow the official WebSocket reference:
 * https://ai.google.dev/api/live and
 * https://ai.google.dev/gemini-api/docs/live-api/get-started-websocket
 */
object GeminiLiveSpec {
    /** Stateful WebSocket endpoint; the API key is appended as a `key` query parameter. */
    const val WEBSOCKET_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    /** Live API input audio: raw little-endian 16-bit PCM at 16 kHz, mono. */
    const val INPUT_SAMPLE_RATE = 16_000

    /** Live API output audio: raw little-endian 16-bit PCM at 24 kHz, mono. */
    const val OUTPUT_SAMPLE_RATE = 24_000

    /** MIME type the realtime input blob must declare, including the sample rate. */
    const val INPUT_MIME_TYPE = "audio/pcm;rate=16000"

    /** Live model used when the user has not chosen one. */
    const val DEFAULT_MODEL = "gemini-3.8-live"

    /** Voice models offered in the Assistant settings picker. */
    val VOICE_MODELS: List<GeminiLiveVoiceModel> = listOf(
        GeminiLiveVoiceModel("gemini-3.8-live", "Gemini 3.8 Live"),
        GeminiLiveVoiceModel("gemini-3.1-flash-live-preview", "Gemini 3.1 Flash Live"),
        GeminiLiveVoiceModel("gemini-2.5-flash-native-audio-preview-12-2025", "Gemini 2.5 Flash Native Audio"),
    )

    /** Reads the model id exactly once so a blank setting can never reach the wire. */
    fun normalizedModel(model: String?): String =
        model?.trim()?.takeIf(String::isNotEmpty) ?: DEFAULT_MODEL

    /** Friendly name for [model], falling back to the raw id for unknown values. */
    fun voiceModelLabel(model: String?): String {
        val id = normalizedModel(model)
        return VOICE_MODELS.firstOrNull { it.id == id }?.label ?: id
    }
}

/** A selectable Gemini Live voice model: [id] goes to the API, [label] to the UI. */
data class GeminiLiveVoiceModel(
    val id: String,
    val label: String,
)

/** One function declaration the model may call, already in Gemini `parameters` form. */
data class GeminiLiveFunctionDeclaration(
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

/** A function call requested by the model. */
data class GeminiLiveFunctionCall(
    val id: String,
    val name: String,
    val args: JsonObject,
)

/** Result sent back for one [GeminiLiveFunctionCall]. */
data class GeminiLiveFunctionResponse(
    val id: String,
    val name: String,
    val response: JsonObject,
)

/** Server signals decoded from `BidiGenerateContentServerMessage`. */
sealed interface GeminiLiveEvent {
    /** The session configuration was accepted; audio may now be streamed. */
    data object SetupComplete : GeminiLiveEvent

    /** A chunk of the model's spoken reply, base64-encoded 24 kHz PCM16. */
    data class Audio(val pcmBase64: String) : GeminiLiveEvent

    /** Incremental transcript of what the user said. */
    data class InputTranscript(val text: String) : GeminiLiveEvent

    /** Incremental transcript of what the model is saying. */
    data class OutputTranscript(val text: String) : GeminiLiveEvent

    /** The model's spoken turn was interrupted (the user barged in). */
    data object Interrupted : GeminiLiveEvent

    /** The model finished its turn and is ready for more audio. */
    data object TurnComplete : GeminiLiveEvent

    /** The model finished generating a response. */
    data object GenerationComplete : GeminiLiveEvent

    /** The model wants tools executed before it continues. */
    data class ToolCall(val calls: List<GeminiLiveFunctionCall>) : GeminiLiveEvent

    /** The server will close the session shortly; [timeLeftSeconds] may be null. */
    data class GoAway(val timeLeftSeconds: Long?) : GeminiLiveEvent

    /** A protocol error reported by the server. */
    data class Failure(val message: String) : GeminiLiveEvent
}

/** Everything the setup message needs; collected before the socket is opened. */
data class GeminiLiveSessionConfig(
    val model: String,
    val voiceName: String?,
    val systemInstruction: String,
    val functions: List<GeminiLiveFunctionDeclaration> = emptyList(),
    /** Silence the server must observe before it decides the user finished speaking. */
    val silenceDurationMs: Int = 600,
    /** Audio kept before detected speech so the first syllable is not clipped. */
    val prefixPaddingMs: Int = 300,
)

/**
 * Builds and parses Gemini Live messages.
 *
 * Everything here is pure — no Android, network, or coroutine types — so the protocol
 * contract is unit testable. Parsing is deliberately tolerant: one frame may bundle
 * audio with transcripts, carry several content parts, or omit optional fields, and a
 * malformed frame degrades to [GeminiLiveEvent.Failure] instead of throwing.
 */
object GeminiLiveProtocol {

    /** Full `wss://` URL for a live session, with the API key as a query parameter. */
    fun endpoint(apiKey: String): String {
        val key = apiKey.trim()
        require(key.isNotEmpty()) { "A Gemini API key is required for Gemini Live." }
        return "${GeminiLiveSpec.WEBSOCKET_ENDPOINT}?key=${urlEncode(key)}"
    }

    /** Percent-encodes a query value; API keys are alphanumeric plus `-_`. */
    internal fun urlEncode(value: String): String = buildString(value.length) {
        value.forEach { char ->
            if (char.isLetterOrDigit() || char == '-' || char == '_' || char == '.' || char == '~') {
                append(char)
            } else {
                append('%')
                append(char.code.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    /** The mandatory first frame of a session. */
    fun setupMessage(config: GeminiLiveSessionConfig): JsonObject = buildJsonObject {
        putJsonObject("setup") {
            put("model", "models/${GeminiLiveSpec.normalizedModel(config.model)}")

            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
                val voice = config.voiceName?.trim()?.takeIf(String::isNotEmpty)
                if (voice != null) {
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") { put("voiceName", voice) }
                        }
                    }
                }
            }

            val instruction = config.systemInstruction.trim()
            if (instruction.isNotEmpty()) {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") { add(buildJsonObject { put("text", instruction) }) }
                }
            }

            // Barge-in is the API default; stating it keeps the behaviour explicit.
            // Turn coverage restricts a turn to real speech activity, so a silent
            // microphone cannot open a turn on its own.
            putJsonObject("realtimeInput") {
                putJsonObject("automaticActivityDetection") {
                    put("prefixPaddingMs", config.prefixPaddingMs.coerceIn(0, 5_000))
                    put("silenceDurationMs", config.silenceDurationMs.coerceIn(0, 10_000))
                }
                put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS")
                put("turnCoverage", "TURN_INCLUDES_ONLY_ACTIVITY")
            }

            // Transcripts keep the on-screen chat in sync with what was actually said.
            put("inputAudioTranscription", JsonObject(emptyMap()))
            put("outputAudioTranscription", JsonObject(emptyMap()))

            if (config.functions.isNotEmpty()) {
                putJsonArray("tools") {
                    add(buildJsonObject {
                        putJsonArray("functionDeclarations") {
                            config.functions.forEach { function ->
                                add(buildJsonObject {
                                    put("name", function.name)
                                    put("description", function.description)
                                    put("parameters", function.parameters)
                                })
                            }
                        }
                    })
                }
            }
        }
    }

    /** One realtime audio frame; [pcmBase64] is little-endian PCM16 mono at 16 kHz. */
    fun audioInputMessage(pcmBase64: String): JsonObject = buildJsonObject {
        putJsonObject("realtimeInput") {
            putJsonObject("audio") {
                put("mimeType", GeminiLiveSpec.INPUT_MIME_TYPE)
                put("data", pcmBase64)
            }
        }
    }

    /** Marks the end of the user's speech so the server answers without waiting for VAD. */
    fun activityEndMessage(): JsonObject = buildJsonObject {
        putJsonObject("realtimeInput") { put("activityEnd", JsonObject(emptyMap())) }
    }

    /** Answers one or more model function calls. */
    fun toolResponseMessage(responses: List<GeminiLiveFunctionResponse>): JsonObject =
        buildJsonObject {
            putJsonObject("toolResponse") {
                putJsonArray("functionResponses") {
                    responses.forEach { response ->
                        add(buildJsonObject {
                            put("id", response.id)
                            put("name", response.name)
                            // The API reads the function payload from `response`.
                            put("response", response.response)
                        })
                    }
                }
            }
        }

    /**
     * Decodes one server frame into zero or more [GeminiLiveEvent]s.
     *
     * A single frame can legitimately contain audio *and* a transcript, so every section
     * is inspected independently instead of using an exclusive `when`.
     */
    fun parseServerMessage(raw: String): List<GeminiLiveEvent> {
        val message = runCatching { GeminiLiveJson.parseToJsonElement(raw) as? JsonObject }
            .getOrNull()
            ?: return listOf(GeminiLiveEvent.Failure("Malformed Gemini Live frame."))

        val events = mutableListOf<GeminiLiveEvent>()

        if (message.containsKey("setupComplete")) events += GeminiLiveEvent.SetupComplete

        message.obj("goAway")?.let { goAway ->
            events += GeminiLiveEvent.GoAway(
                timeLeftSeconds = goAway.stringOrNull("timeLeft")?.let(::grpcDurationToSeconds),
            )
        }

        message.obj("toolCall")?.let { toolCall ->
            val calls = toolCall.array("functionCalls").mapNotNull(::parseFunctionCall)
            if (calls.isNotEmpty()) events += GeminiLiveEvent.ToolCall(calls)
        }

        message.obj("toolCallCancellation")?.let { cancellation ->
            val ids = cancellation.array("ids").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (ids.isNotEmpty()) {
                events += GeminiLiveEvent.Failure(
                    "Gemini Live cancelled tool calls: ${ids.joinToString()}",
                )
            }
        }

        message.obj("serverContent")?.let { parseServerContent(it, events) }

        message.obj("error")?.let { error ->
            events += GeminiLiveEvent.Failure(
                error.stringOrNull("message") ?: "Gemini Live reported an error.",
            )
        }

        return events
    }

    private fun parseServerContent(content: JsonObject, events: MutableList<GeminiLiveEvent>) {
        content.obj("modelTurn")?.let { turn ->
            turn.array("parts").forEach { part ->
                val partObject = part as? JsonObject ?: return@forEach
                // camelCase and snake_case are both seen in the wild for inline data.
                val inline = partObject.obj("inlineData") ?: partObject.obj("inline_data")
                    ?: return@forEach
                val data = inline.stringOrNull("data")
                if (!data.isNullOrEmpty() && isAudioMime(inline.stringOrNull("mimeType"))) {
                    events += GeminiLiveEvent.Audio(data)
                }
            }
        }

        content.obj("inputTranscription")?.stringOrNull("text")
            ?.takeIf(String::isNotEmpty)
            ?.let { events += GeminiLiveEvent.InputTranscript(it) }

        content.obj("outputTranscription")?.stringOrNull("text")
            ?.takeIf(String::isNotEmpty)
            ?.let { events += GeminiLiveEvent.OutputTranscript(it) }

        if (content.booleanOrFalse("interrupted")) events += GeminiLiveEvent.Interrupted
        if (content.booleanOrFalse("generationComplete")) events += GeminiLiveEvent.GenerationComplete
        if (content.booleanOrFalse("turnComplete")) events += GeminiLiveEvent.TurnComplete
    }

    private fun parseFunctionCall(element: JsonElement): GeminiLiveFunctionCall? {
        val call = element as? JsonObject ?: return null
        val name = call.stringOrNull("name")?.takeIf(String::isNotBlank) ?: return null
        return GeminiLiveFunctionCall(
            id = call.stringOrNull("id").orEmpty(),
            name = name,
            args = call["args"] as? JsonObject ?: JsonObject(emptyMap()),
        )
    }

    private fun isAudioMime(mimeType: String?): Boolean =
        mimeType == null || mimeType.startsWith("audio/", ignoreCase = true)

    /** Converts a protobuf `Duration` (`"12.5s"`); an unparsable value yields `null`. */
    internal fun grpcDurationToSeconds(raw: String): Long? =
        raw.trim().removeSuffix("s").toDoubleOrNull()?.toLong()
}

/** Lenient JSON instance: unknown keys are ignored so new server fields never break parsing. */
internal val GeminiLiveJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

// ---- tolerant accessors: a wrong shape reads as "absent" and never throws ----

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): JsonArray =
    this[key] as? JsonArray ?: JsonArray(emptyList())

internal fun JsonObject.stringOrNull(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.contentOrNull
}

internal fun JsonObject.booleanOrFalse(key: String): Boolean {
    val primitive = this[key] as? JsonPrimitive ?: return false
    return primitive.contentOrNull.equals("true", ignoreCase = true)
}
