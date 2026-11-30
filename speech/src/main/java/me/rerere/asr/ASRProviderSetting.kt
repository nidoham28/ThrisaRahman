package me.rerere.asr

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
sealed class ASRProviderSetting {
    abstract val id: Uuid
    abstract val name: String

    // Describes our adapter, not every API offered by this vendor.
    val supportsServerVadVoiceMode: Boolean
        get() = this is OpenAIRealtime || this is DashScope || this is Volcengine

    abstract fun copyProvider(
        id: Uuid = this.id,
        name: String = this.name,
    ): ASRProviderSetting

    @Serializable
    @SerialName("openai_realtime")
    data class OpenAIRealtime(
        override val id: Uuid = Uuid.random(),
        override val name: String = "OpenAI Realtime ASR",
        val apiKey: String = "",
        val websocketUrl: String = "wss://api.openai.com/v1/realtime?intent=transcription",
        val model: String = "gpt-4o-transcribe",
        val language: String = "",
        val prompt: String = "",
        val sampleRate: Int = 24000,
        val vadThreshold: Float = 0.5f,
        val prefixPaddingMs: Int = 300,
        val silenceDurationMs: Int = 500,
    ) : ASRProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
        ): ASRProviderSetting {
            return this.copy(
                id = id,
                name = name,
            )
        }
    }

    @Serializable
    @SerialName("dashscope")
    data class DashScope(
        override val id: Uuid = Uuid.random(),
        override val name: String = "DashScope ASR",
        val apiKey: String = "",
        val websocketUrl: String = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime",
        val model: String = "qwen3-asr-flash-realtime",
        val language: String = "",
        val sampleRate: Int = 16000,
        val vadThreshold: Float = 0.0f,
        val silenceDurationMs: Int = 400,
    ) : ASRProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
        ): ASRProviderSetting {
            return this.copy(
                id = id,
                name = name,
            )
        }
    }

    @Serializable
    @SerialName("volcengine")
    data class Volcengine(
        override val id: Uuid = Uuid.random(),
        override val name: String = "Volcengine ASR",
        val apiKey: String = "",
        val websocketUrl: String = VOLCENGINE_ASR_WEBSOCKET_URL,
        val resourceId: String = "volc.seedasr.sauc.duration",
        val language: String = "",
        val silenceDurationMs: Int = 800,
    ) : ASRProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
        ): ASRProviderSetting {
            return this.copy(
                id = id,
                name = name,
            )
        }
    }

    /**
     * Xiaomi MiMo ASR (mimo-v2.5-asr).
     *
     * Unlike OpenAIRealtime / DashScope / Volcengine, MiMo ASR is an OpenAI-compatible
     * chat/completions one-shot HTTP recognition endpoint, not a WebSocket streaming API.
     * While recording, the client splits audio by [segmentDurationSec], converts each segment's PCM to WAV,
     * base64-encodes it, and embeds it in the messages[].content[].input_audio.data field, then POSTs to
     * {baseUrl}/chat/completions; the result comes back in choices[0].message.content.
     *
     * Official docs: https://platform.xiaomimimo.com/docs/zh-CN/api/audio/Speech-Recognition
     */
    @Serializable
    @SerialName("mimo")
    data class MiMo(
        override val id: Uuid = Uuid.random(),
        override val name: String = "MiMo ASR",
        val apiKey: String = "",
        val baseUrl: String = "https://api.xiaomimimo.com/v1",
        val model: String = "mimo-v2.5-asr",
        // auto | zh | en; when blank, asr_options is not sent and the server defaults to auto
        val language: String = "auto",
        val sampleRate: Int = 16000,
        // How many seconds between automatic flushes of the current buffer (upload + recognition). 0 disables automatic
        // segmentation, so the whole recording is uploaded only when the user calls stop() (note MiMo's raw
        // per-request limit is about 7.5MB, roughly 234 seconds at 16kHz/16bit/mono).
        val segmentDurationSec: Int = 30,
    ) : ASRProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
        ): ASRProviderSetting {
            return this.copy(
                id = id,
                name = name,
            )
        }
    }

    /**
     * StepFun Step ASR (stepaudio-2.5-asr).
     *
     * Like MiMo, it is a one-shot HTTP submission with segmented uploads, with three differences:
     * 1) Authentication uses the standard `Authorization: Bearer` rather than an `api-key` header
     * 2) The server responds as a streaming SSE (text/event-stream), with event types
     *    transcript.text.delta / transcript.text.done / error
     * 3) It accepts PCM base64 directly and does not need WAV header wrapping
     *
     * The client splits audio by [segmentDurationSec], base64-encodes each segment's PCM, and POSTs it to
     * {baseUrl}/v1/audio/asr/sse, streaming deltas into the partial transcript and, on done, appending the complete
     * segment text to completedTranscripts.
     *
     * Official docs: https://platform.stepfun.com/docs/zh/api-reference/audio/asr-sse
     */
    @Serializable
    @SerialName("step")
    data class Step(
        override val id: Uuid = Uuid.random(),
        override val name: String = "Step ASR",
        val apiKey: String = "",
        val baseUrl: String = "https://api.stepfun.com",
        val model: String = "stepaudio-2.5-asr",
        // auto | zh | en; when blank, the language field is not sent and the server defaults to auto
        val language: String = "auto",
        val sampleRate: Int = 16000,
        // How many seconds between automatic flushes (upload + recognition). 0 = upload only on stop()
        val segmentDurationSec: Int = 30,
        // Inverse Text Normalization: turns "three hundred" into "300" and so on
        val enableItn: Boolean = true,
        // Whether to return word-level timestamps (rikkahub does not consume timestamps today; off by default to save tokens)
        val enableTimestamp: Boolean = false,
        // Hotword list, improving recognition accuracy for proper nouns and terminology
        val hotwords: List<String> = emptyList(),
    ) : ASRProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
        ): ASRProviderSetting {
            return this.copy(
                id = id,
                name = name,
            )
        }
    }

    /**
     * DeepSeek speech recognition. [POST {baseUrl}/v1/tools/asr] uploads the whole audio segment as multipart (file field);
     * non-streaming, at most 120 seconds / 8 MiB per request, language auto-detected, with no model or language parameters.
     * The client uploads in segments by [segmentDurationSec] (WAV), forcing a split when the per-request limit is exceeded.
     *
     * Official docs: https://api-docs.deepseek.com/zh-cn/guides/asr
     */
    @Serializable
    @SerialName("deepseek")
    data class DeepSeek(
        override val id: Uuid = Uuid.random(),
        override val name: String = "DeepSeek ASR",
        val apiKey: String = "",
        val baseUrl: String = "https://api.deepseek.com",
        // 8000 | 16000 | 22050 | 24000 | 32000 | 44100 | 48000
        val sampleRate: Int = 16000,
        // How many seconds between automatic uploads of a segment; 0 = upload only on stop() (still subject to the 120-second per-request limit)
        val segmentDurationSec: Int = 30,
    ) : ASRProviderSetting() {
        override fun copyProvider(id: Uuid, name: String): ASRProviderSetting =
            copy(id = id, name = name)
    }

    companion object {
        val Types by lazy {
            listOf(
                OpenAIRealtime::class,
                DashScope::class,
                Volcengine::class,
                MiMo::class,
                Step::class,
                DeepSeek::class,
            )
        }
    }
}

const val VOLCENGINE_ASR_WEBSOCKET_URL = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async"
