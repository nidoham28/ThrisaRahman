package me.rerere.tts.provider.providers

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.tts.model.AudioChunk
import me.rerere.tts.model.AudioFormat
import me.rerere.tts.model.TTSRequest
import me.rerere.tts.provider.TTSProvider
import me.rerere.tts.provider.TTSProviderException
import me.rerere.tts.provider.TTSProviderSetting
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

private const val TAG = "DeepSeekTTSProvider"
private const val PCM_SAMPLE_RATE = 24000
private val JSON_MEDIA_TYPE = "application/json".toMediaType()

/**
 * DeepSeek speech synthesis (REST whole-segment synthesis).
 *
 * [POST {baseUrl}/v1/tools/tts] with a body of `{text, voice_id, format}`. The audio is streamed back in the response
 * body; the whole body is read here before emitting, so if the server fails midway it disconnects and the read throws,
 * never treating half an audio segment as success.
 * PCM (24kHz / 16bit / mono) is requested and AudioPlayer adds the WAV header, avoiding an indeterminate length field in
 * a streaming WAV header.
 *
 * Official docs: https://api-docs.deepseek.com/zh-cn/guides/tts
 */
class DeepSeekTTSProvider : TTSProvider<TTSProviderSetting.DeepSeek> {
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    override fun generateSpeech(
        context: Context,
        providerSetting: TTSProviderSetting.DeepSeek,
        request: TTSRequest
    ): Flow<AudioChunk> = flow {
        val requestBody = buildJsonObject {
            put("text", request.text)
            put("voice_id", providerSetting.voiceId)
            put("format", "pcm")
        }

        Log.i(TAG, "generateSpeech: voice=${providerSetting.voiceId} length=${request.text.length}")

        val httpRequest = Request.Builder()
            .url("${providerSetting.baseUrl.trimEnd('/')}/v1/tools/tts")
            .addHeader("Authorization", "Bearer ${providerSetting.apiKey}")
            .post(requestBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val audioBytes = httpClient.newCall(httpRequest).execute().use { response ->
            if (!response.isSuccessful) {
                val errorBody = runCatching { response.body.string() }.getOrNull().orEmpty()
                throw TTSProviderException(
                    message = "DeepSeek TTS request failed: HTTP ${response.code} ${response.message}. body=$errorBody",
                    statusCode = response.code
                )
            }
            response.body.bytes()
        }

        if (audioBytes.isEmpty()) {
            throw Exception("DeepSeek TTS returned 0 bytes")
        }

        emit(
            AudioChunk(
                data = audioBytes,
                format = AudioFormat.PCM,
                sampleRate = PCM_SAMPLE_RATE,
                isLast = true,
                metadata = mapOf(
                    "provider" to "deepseek",
                    "voice" to providerSetting.voiceId,
                )
            )
        )
    }.flowOn(Dispatchers.IO)
}
