package com.naira.assistant.core.sound

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech as AndroidTextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.naira.assistant.ai.AssistantApiService
import com.naira.assistant.core.config.API_KEYS
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.CharacterVoice
import com.naira.assistant.domain.settings.AssistantVoice
import com.naira.assistant.domain.settings.SpeechSettingsStorage
import com.k2fsa.sherpa.onnx.mithi.MithiEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.rerere.tts.controller.AudioPlayer
import me.rerere.tts.model.AudioFormat as TtsAudioFormat
import me.rerere.tts.model.TTSResponse
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

enum class SpeechEngine(val label: String, val description: String) {
    SYSTEM("System", "Local Device TTS"),
    ADVANCED("Advanced", "Gemini TTS"),
    CUSTOM("Custom", "Custom TTS Provider"),
    NEKO("Neko", "Offline Neko Speak (Charvi)")
}

/**
 * Speaks with the user's selected local or Gemini TTS engine.
 *
 * The system engine is created once and reused for every utterance — engine
 * init costs 150-500 ms, which used to be paid per spoken sentence. For the
 * Gemini engine, [prefetch] starts generating the next sentence's audio while
 * the current one plays, so playback flows back-to-back, and the raw PCM is
 * streamed straight into an [AudioTrack] (no WAV container, no MediaPlayer
 * prepare step) so the first sentence starts within ~20 ms of arriving.
 */
class TextToSpeech(
    context: Context,
    /** BCP-47 tag the local engine should speak (e.g. "bn-BD", "en-US"). */
    private val language: String = "en-US",
) : Closeable {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val speechSettings = SpeechSettingsStorage(appContext)
    private val assistantApi = AssistantApiService(appContext)
    private var customAudioPlayer: AudioPlayer? = null

    private val playbackLock = Any()
    private var activePlayback: PcmPlayback? = null
    private var activeSpeechJob: Job? = null

    // Reused system engine (null = not created / init failed and was dropped).
    private var systemEngine: AndroidTextToSpeech? = null
    private var systemEngineReady: CompletableDeferred<Result<AndroidTextToSpeech>>? = null

    // Offline Mithi Tiny (Neko Speak "Charvi") engine, created lazily on first use.
    private var mithiEngine: MithiEngine? = null
    private val mithiLock = Any()
    private val mithiSynthLock = Mutex()

    /**
     * Locale/voice selection is applied once per engine instead of once per
     * sentence: `setLanguage` reloads the engine's language data and reading
     * `engine.voices` is a binder round trip, which together cost 30-100 ms per
     * spoken sentence. The key covers everything the selection depends on.
     */
    private var appliedVoiceKey: String? = null

    /** Generates speech off the caller, so [prefetch] works while playback runs. */
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Single-slot cache for the Gemini TTS prefetch (see [prefetch]). */
    private var prefetched: Prefetch? = null

    @Volatile private var closed = false

    /** Generates speech remotely with Gemini, then plays it through Android audio playback. */
    suspend fun speak(text: String, onPlaybackStarted: () -> Unit): Result<Unit> {
        var requestJob: Job? = null
        return try {
            require(text.isNotBlank()) { "Text cannot be blank" }
            check(!closed) { "TTS has already been closed" }

            val job = currentCoroutineContext()[Job]
            requestJob = job
            synchronized(playbackLock) {
                activeSpeechJob?.takeIf { it !== job }?.cancel()
                stopPlaybackLocked()
                activeSpeechJob = job
            }

            val voice = speechSettings.getCharacter().voice
            when (runCatching { SpeechEngine.valueOf(speechSettings.getEngine()) }
                .getOrDefault(SpeechEngine.SYSTEM)) {
                SpeechEngine.SYSTEM -> speakOnDevice(text.trim(), voice, onPlaybackStarted)
                SpeechEngine.ADVANCED -> {
                    val apiKey = API_KEYS(appContext).trim()
                    check(apiKey.isNotEmpty()) {
                        "Add a Gemini API key in Settings → Providers & API Keys → API Keys to use Gemini TTS."
                    }
                    val geminiVoice = speechSettings.getGeminiTtsVoice()
                    val prefetchedSpeech = takePrefetch(text, prefetchVoiceKey(SpeechEngine.ADVANCED, geminiVoice))
                    val pcm = prefetchedSpeech?.audio
                        ?: generateGeminiSpeech(apiKey, text.trim(), geminiVoice)
                    coroutineContext.ensureActive()
                    check(!closed) { "TTS has already been closed" }
                    playPcm(pcm, onPlaybackStarted)
                }
                SpeechEngine.CUSTOM -> {
                    val prefetchedSpeech = takePrefetch(text, prefetchVoiceKey(SpeechEngine.CUSTOM, ""))
                    val audio = prefetchedSpeech?.audio ?: generateCustomSpeechAudio(text.trim())
                    coroutineContext.ensureActive()
                    check(!closed) { "TTS has already been closed" }
                    playCustomAudio(audio, onPlaybackStarted)
                }
                SpeechEngine.NEKO -> {
                    val prefetchedSpeech = takePrefetch(text, prefetchVoiceKey(SpeechEngine.NEKO, ""))
                    val pcm = prefetchedSpeech?.audio ?: generateMithiSpeech(text.trim())
                    coroutineContext.ensureActive()
                    check(!closed) { "TTS has already been closed" }
                    playPcm(pcm, onPlaybackStarted)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            synchronized(playbackLock) {
                if (activeSpeechJob === requestJob) activeSpeechJob = null
            }
        }
    }

    /**
     * Starts generating audio for an upcoming utterance in the background so
     * [speak] can start playing it the moment the previous sentence ends.
     * A no-op for the system engine (it has no per-utterance setup cost) and
     * when the slot already holds the same text. Cancelled by [stop]/[close].
     *
     * Both remote engines are prefetched: Gemini streams PCM, while the custom
     * provider pays a full HTTP round trip plus container decode per sentence -
     * that latency is exactly what used to be audible between sentences.
     */
    fun prefetch(text: String) {
        if (closed) return
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val engine = runCatching { SpeechEngine.valueOf(speechSettings.getEngine()) }
            .getOrDefault(SpeechEngine.SYSTEM)
        if (engine == SpeechEngine.SYSTEM) return

        synchronized(playbackLock) {
            if (closed) return
            val voice = when (engine) {
                SpeechEngine.ADVANCED -> speechSettings.getGeminiTtsVoice()
                else -> ""
            }
            if (prefetched?.text == trimmed && prefetched?.voice == prefetchVoiceKey(engine, voice)) return
            prefetched?.pcm?.cancel()
            val pending = prefetchScope.async {
                when (engine) {
                    SpeechEngine.ADVANCED -> {
                        val apiKey = API_KEYS(appContext).trim()
                        check(apiKey.isNotEmpty()) { "Gemini TTS API key is missing." }
                        PrefetchedSpeech(
                            audio = generateGeminiSpeech(apiKey, trimmed, voice),
                            format = PrefetchedSpeech.Format.PCM,
                        )
                    }
                    SpeechEngine.CUSTOM -> PrefetchedSpeech(
                        audio = generateCustomSpeechAudio(trimmed),
                        format = PrefetchedSpeech.Format.MP3,
                    )
                    SpeechEngine.NEKO -> PrefetchedSpeech(
                        audio = generateMithiSpeech(trimmed),
                        format = PrefetchedSpeech.Format.PCM,
                    )
                    SpeechEngine.SYSTEM -> error("The system engine is not prefetched.")
                }
            }
            prefetched = Prefetch(
                text = trimmed,
                voice = prefetchVoiceKey(engine, voice),
                pcm = pending,
            )
        }
    }

    /** Stops any current Gemini request or audio playback, and drops the prefetch. */
    fun stop() {
        synchronized(playbackLock) {
            activeSpeechJob?.cancel(CancellationException("Speech stopped"))
            activeSpeechJob = null
            stopPlaybackLocked()
            prefetched?.pcm?.cancel()
            prefetched = null
        }
        systemEngine?.stop()
        mithiEngine?.stop()
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
        prefetchScope.cancel()
        synchronized(playbackLock) {
            systemEngine?.shutdown()
            systemEngine = null
            systemEngineReady = null
        }
        synchronized(mithiLock) {
            mithiEngine?.release()
            mithiEngine = null
        }
        customAudioPlayer?.let { player ->
            Handler(Looper.getMainLooper()).post { runCatching { player.stop(); player.clear(); player.release() } }
            customAudioPlayer = null
        }
        assistantApi.close()
    }

    // ------------------------------------------------------------------ system engine

    /** Returns the shared engine, creating it on first use. */
    private fun systemEngineHandle(): Pair<AndroidTextToSpeech, CompletableDeferred<Result<AndroidTextToSpeech>>> =
        synchronized(playbackLock) {
            val engine = systemEngine
            val ready = systemEngineReady
            if (engine != null && ready != null) {
                engine to ready
            } else {
                val newReady = CompletableDeferred<Result<AndroidTextToSpeech>>()
                var engineRef: AndroidTextToSpeech? = null
                val newEngine = AndroidTextToSpeech(appContext) { status ->
                    // AndroidTextToSpeech dispatches the init callback through the
                    // Looper, so it always runs after engineRef is assigned below.
                    val created = engineRef
                    if (status == AndroidTextToSpeech.SUCCESS && created != null) {
                        newReady.complete(Result.success(created))
                    } else {
                        newReady.complete(
                            Result.failure(IllegalStateException("Local device speech is unavailable."))
                        )
                    }
                }
                engineRef = newEngine
                systemEngine = newEngine
                systemEngineReady = newReady
                newEngine to newReady
            }
        }

    private suspend fun speakOnDevice(
        text: String,
        voice: CharacterVoice,
        onPlaybackStarted: () -> Unit,
    ) {
        val (engine, ready) = systemEngineHandle()
        val initialised = ready.await().getOrNull()
        if (initialised == null) {
            // Init failed — drop the broken engine so a later speak retries from scratch.
            synchronized(playbackLock) {
                systemEngine?.shutdown()
                systemEngine = null
                systemEngineReady = null
            }
            check(!closed) { "TTS has already been closed" }
            error("Local device speech is unavailable.")
        }
        check(!closed) { "TTS has already been closed" }

        // A half-broken OEM engine can accept speak() and never call back, which
        // would pin the voice loop in Speaking forever, so the wait is bounded by
        // the expected speaking time plus generous slack.
        val timeoutMillis = estimateSpeechDurationMillis(text) + UTTERANCE_WATCHDOG_SLACK_MILLIS
        val completed = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val utteranceId = UUID.randomUUID().toString()
                // Speak the assistant's configured language, not the device default -
                // a Bangla reply read by an English voice is unintelligible. Fall back
                // to the engine default when the voice data isn't installed. The
                // selection is skipped while the engine already speaks this voice.
                applyLocalVoiceSelection(initialised, voice)
                initialised.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {
                        if (id == utteranceId) onPlaybackStarted()
                    }
                    override fun onDone(id: String?) {
                        if (id == utteranceId && continuation.isActive) {
                            continuation.resumeWith(Result.success(Unit))
                        }
                    }

                    private fun handleSpeechError(id: String?) {
                        if (id == utteranceId && continuation.isActive) continuation.resumeWith(
                            Result.failure(IllegalStateException("Local device speech failed."))
                        )
                    }

                    @Deprecated("Deprecated in Android")
                    @Suppress("DEPRECATION")
                    override fun onError(id: String?) = handleSpeechError(id)

                    override fun onError(id: String?, errorCode: Int) = handleSpeechError(id)

                    override fun onStop(id: String?, interrupted: Boolean) = Unit
                })
                val result = initialised.speak(text, AndroidTextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
                if (result == AndroidTextToSpeech.ERROR && continuation.isActive) {
                    continuation.resumeWith(
                        Result.failure(IllegalStateException("Local device speech could not start."))
                    )
                }
                continuation.invokeOnCancellation { initialised.stop() }
            }
        }
        if (completed == null) error("Local device speech timed out.")
    }

    /**
     * Applies the requested language and voice once per engine. Re-applying them
     * for every sentence adds a binder round trip plus a language-data load to the
     * gap between sentences, which is audible in a spoken reply.
     */
    private fun applyLocalVoiceSelection(engine: AndroidTextToSpeech, voice: CharacterVoice) {
        val key = "$language|$voice"
        if (appliedVoiceKey == key) return
        when (engine.setLanguage(Locale.forLanguageTag(language))) {
            AndroidTextToSpeech.LANG_MISSING_DATA,
            AndroidTextToSpeech.LANG_NOT_SUPPORTED -> engine.language = Locale.getDefault()
        }
        selectLocalVoice(engine, voice)
        appliedVoiceKey = key
    }

    // ------------------------------------------------------------------ Gemini engine

    private suspend fun generateGeminiSpeech(
        apiKey: String,
        text: String,
        voice: String,
    ): ByteArray =
        withContext(Dispatchers.IO) {
            val output = ByteArrayOutputStream()
            assistantApi.generateSpeech(
                apiKey = apiKey,
                text = text,
                model = speechSettings.getGeminiTtsModel(),
                voiceName = voice,
            ).collect { chunk ->
                require(chunk.format == me.rerere.tts.model.AudioFormat.PCM) {
                    "Gemini TTS returned unsupported audio format: ${chunk.format}"
                }
                output.write(chunk.data)
            }
            output.toByteArray()
        }

    private suspend fun speakWithCustomProvider(text: String, onPlaybackStarted: () -> Unit) {
        val audio = generateCustomSpeechAudio(text)
        coroutineContext.ensureActive()
        check(!closed) { "TTS has already been closed" }
        playCustomAudio(audio, onPlaybackStarted)
    }

    /**
     * Fetches and decodes the custom provider's audio. Kept separate from
     * playback so [prefetch] can run it while the previous sentence is speaking.
     */
    private suspend fun generateCustomSpeechAudio(text: String): ByteArray {
        val userId = com.naira.assistant.core.service.SupabaseAuthService().currentUser()?.uid
        val apiKey = userId?.let { ApiKeyStorage(appContext).getCustomTtsApiKey(it) }.orEmpty().trim()
        check(apiKey.isNotEmpty()) { "Add an API key in Settings → Speech & Voice → Custom TTS Provider." }
        val baseUrl = speechSettings.getCustomTtsBaseUrl().trim()
        check(baseUrl.isNotEmpty()) { "Set an API base URL in Settings → Speech & Voice → Custom TTS Provider." }
        val model = speechSettings.getCustomTtsModel().trim()
        check(model.isNotEmpty()) { "Set a model in Settings → Speech & Voice → Custom TTS Provider." }
        val audio = withContext(Dispatchers.IO) {
            val output = ByteArrayOutputStream()
            assistantApi.generateCustomSpeech(
                apiKey = apiKey,
                baseUrl = baseUrl,
                model = model,
                voice = speechSettings.getCustomTtsVoice(),
                text = text,
            ).collect { chunk -> output.write(chunk.data) }
            output.toByteArray()
        }
        check(audio.isNotEmpty()) { "Custom TTS returned no audio." }
        return audio
    }

    private suspend fun playCustomAudio(audio: ByteArray, onPlaybackStarted: () -> Unit) {
        withContext(Dispatchers.Main.immediate) {
            val player = customAudioPlayer ?: AudioPlayer(appContext).also { customAudioPlayer = it }
            onPlaybackStarted()
            player.play(TTSResponse(audioData = audio, format = TtsAudioFormat.MP3))
        }
    }

    // ------------------------------------------------------------------ Neko (Mithi Tiny)

    /**
     * Runs the bundled offline Mithi Tiny model with the female Charvi voice and
     * returns 24 kHz mono 16-bit PCM, the same format [playPcm] consumes.
     */
    private suspend fun generateMithiSpeech(text: String): ByteArray =
        withContext(Dispatchers.IO) {
            // The engine is single-threaded (shared stop flag + session handles), and
            // prefetch may overlap with speak, so serialize synthesis.
            mithiSynthLock.withLock {
                val engine = synchronized(mithiLock) {
                    mithiEngine ?: MithiEngine(appContext).also { mithiEngine = it }
                }
                val samples = engine.synthesize(
                    text = text,
                    language = mithiLanguageCode(language),
                    voice = MithiEngine.DEFAULT_VOICE,
                )
                check(samples.isNotEmpty()) { "Neko Speak returned no audio." }
                floatToPcm16(samples)
            }
        }

    private fun mithiLanguageCode(tag: String): String {
        val primary = tag.substringBefore('-').lowercase(Locale.ROOT)
        return if (primary in MithiEngine.LANGUAGES) primary else MithiEngine.DEFAULT_LANGUAGE
    }

    private fun floatToPcm16(samples: FloatArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val clamped = samples[i].coerceIn(-1f, 1f)
            val value = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
            bytes[i * 2] = (value and 0xFF).toByte()
            bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    /**
     * Cache key for a prefetched utterance. It covers the engine plus every
     * setting the generated audio depends on, so a settings change between the
     * prefetch and the playback can never reuse stale audio.
     */
    private fun prefetchVoiceKey(engine: SpeechEngine, voice: String): String = when (engine) {
        SpeechEngine.ADVANCED ->
            "${engine.name}|$voice|${speechSettings.getGeminiTtsModel()}"
        SpeechEngine.CUSTOM ->
            "${engine.name}|${speechSettings.getCustomTtsBaseUrl()}|" +
                "${speechSettings.getCustomTtsModel()}|${speechSettings.getCustomTtsVoice()}"
        SpeechEngine.NEKO -> "${engine.name}|${mithiLanguageCode(language)}"
        SpeechEngine.SYSTEM -> engine.name
    }

    /** Returns the prefetched audio for [text] if one matches, consuming the slot. */
    private suspend fun takePrefetch(text: String, voiceKey: String): PrefetchedSpeech? {
        val candidate = synchronized(playbackLock) {
            val p = prefetched
            prefetched = null
            p
        }
        if (candidate == null || candidate.text != text.trim() || candidate.voice != voiceKey) {
            candidate?.pcm?.cancel()
            return null
        }
        return try {
            candidate.pcm.await()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            null // the prefetch failed; generate fresh so [speak] reports the real error
        }
    }

    private class Prefetch(
        val text: String,
        val voice: String,
        val pcm: Deferred<PrefetchedSpeech>,
    )

    /** Audio generated ahead of playback, tagged with the container it is encoded in. */
    private class PrefetchedSpeech(
        val audio: ByteArray,
        val format: Format,
    ) {
        enum class Format { PCM, MP3 }
    }

    private fun selectLocalVoice(engine: AndroidTextToSpeech, selected: CharacterVoice) {
        val requestedLocale = Locale.forLanguageTag(language)
        val availableVoices = engine.voices
        val requestedLanguageVoices = availableVoices.filter {
            it.locale.language.equals(requestedLocale.language, ignoreCase = true)
        }
        val activeLocale = requestedLocale.takeIf { requestedLanguageVoices.isNotEmpty() }
            ?: Locale.getDefault()
        val languageVoices = requestedLanguageVoices.ifEmpty {
            availableVoices.filter {
                it.locale.language.equals(activeLocale.language, ignoreCase = true)
            }
        }
        val matchingVoice = languageVoices
            .filter { it.matchesGender(selected.localVoiceGender) }
            .sortedByDescending { it.locale.country.equals(activeLocale.country, ignoreCase = true) }
            .firstOrNull()
        val defaultVoice = languageVoices
            .sortedByDescending { it.locale.country.equals(activeLocale.country, ignoreCase = true) }
            .firstOrNull()
        (matchingVoice ?: defaultVoice)?.let { engine.voice = it }
    }

    private fun android.speech.tts.Voice.matchesGender(selected: AssistantVoice): Boolean {
        val tokens = name.lowercase(Locale.ROOT).split(Regex("[^a-z]+"))
        return when (selected) {
            AssistantVoice.FEMALE -> "female" in tokens || "woman" in tokens
            AssistantVoice.MALE -> "male" in tokens || "man" in tokens
        }
    }

    // ------------------------------------------------------------------ audio playback

    /** Gemini 2.5+ TTS returns 24 kHz mono 16-bit PCM. */
    private companion object {
        const val SAMPLE_RATE = 24_000
        const val WRITE_CHUNK_BYTES = 8_192

        /** Conservative local-engine speaking rate used to size the watchdog. */
        const val ESTIMATED_SPEECH_CHARS_PER_SECOND = 10L
        const val MIN_UTTERANCE_TIMEOUT_MILLIS = 5_000L
        const val UTTERANCE_WATCHDOG_SLACK_MILLIS = 10_000L
    }

    /** Upper bound for one local utterance, so a silent engine cannot hang the loop. */
    private fun estimateSpeechDurationMillis(text: String): Long =
        (text.length * 1_000L / ESTIMATED_SPEECH_CHARS_PER_SECOND)
            .coerceAtLeast(MIN_UTTERANCE_TIMEOUT_MILLIS)

    private suspend fun playPcm(pcm: ByteArray, onPlaybackStarted: () -> Unit) {
        val playback = PcmPlayback(pcm)
        synchronized(playbackLock) {
            check(!closed) { "TTS has already been closed" }
            activePlayback = playback
        }
        try {
            playback.start()
            playback.await(onPlaybackStarted)
        } catch (e: CancellationException) {
            synchronized(playbackLock) {
                if (activePlayback === playback) stopPlaybackLocked()
            }
            throw e
        } finally {
            synchronized(playbackLock) {
                if (activePlayback === playback) activePlayback = null
            }
            playback.release()
        }
    }

    private fun stopPlaybackLocked() {
        customAudioPlayer?.let { player ->
            Handler(Looper.getMainLooper()).post { runCatching { player.stop(); player.clear() } }
        }
        val playback = activePlayback ?: return
        activePlayback = null
        playback.release()
        playback.done.complete(Unit)
    }

    /**
     * Streams raw PCM into an [AudioTrack] instead of wrapping it in a WAV and
     * handing it to MediaPlayer. [AudioTrack] in MODE_STREAM starts playing the
     * moment the first chunk is written - no prepareAsync round trip - so the
     * gap between two prefetched sentences drops to a few milliseconds.
     *
     * Writes are non-blocking and interleaved with [ensureActive] checks, so
     * [release] from any thread cancels playback immediately without waiting
     * for a blocking write to return.
     */
    private inner class PcmPlayback(private val pcm: ByteArray) {
        val done = CompletableDeferred<Unit>()
        private val focusLost = AtomicBoolean(false)
        private var focusRequest: AudioFocusRequest? = null
        @Volatile
        private var track: AudioTrack? = null

        fun start() {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBuf > 0) { "Audio playback is unavailable on this device." }
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener({ change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                    ) {
                        focusLost.set(true)
                        synchronized(playbackLock) {
                            track?.pause()
                        }
                    }
                }, Handler(Looper.getMainLooper()))
                .build()
            check(audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                "Audio focus is unavailable for speech playback."
            }
            focusRequest = request
            synchronized(playbackLock) {
                check(!focusLost.get()) { "Audio focus was lost before speech playback started." }
                track = AudioTrack(
                    audioAttributes,
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    maxOf(minBuf, WRITE_CHUNK_BYTES) * 2,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                ).apply { play() } // starts at once; plays silence until the first write lands
            }
        }

        suspend fun await(onPlaybackStarted: () -> Unit) = withContext(Dispatchers.IO) {
            val t = track ?: error("Playback was not started.")
            var offset = 0
            var notifiedPlaybackStarted = false
            while (offset < pcm.size) {
                currentCoroutineContext().ensureActive()
                check(!focusLost.get()) { "Speech playback stopped because audio focus was lost." }
                val written = t.write(
                    pcm, offset, minOf(WRITE_CHUNK_BYTES, pcm.size - offset), AudioTrack.WRITE_NON_BLOCKING
                )
                when {
                    written < 0 -> error("Audio playback failed (code $written).")
                    written == 0 -> delay(10) // buffer full - let it drain a little
                    else -> {
                        offset += written
                        if (!notifiedPlaybackStarted) {
                            onPlaybackStarted()
                            notifiedPlaybackStarted = true
                        }
                    }
                }
            }
            // stop() drains the already-written buffer before stopping; the head
            // position then reaches the final frame once playback is done. The
            // runCatching guards only fire when stop/release raced this coroutine -
            // cancellation handles the exit in that case.
            runCatching { t.stop() }
            val totalFrames = pcm.size / 2
            // Deadline = full playback duration + slack, so a device whose head
            // position never advances can't hang the voice loop in Speaking.
            val deadlineMs = System.currentTimeMillis() + (totalFrames * 1000L / SAMPLE_RATE) + 2_000
            while (System.currentTimeMillis() < deadlineMs) {
                currentCoroutineContext().ensureActive()
                check(!focusLost.get()) { "Speech playback stopped because audio focus was lost." }
                val head = runCatching { t.playbackHeadPosition }.getOrDefault(totalFrames)
                if (head >= totalFrames) break
                delay(20)
            }
            done.complete(Unit)
        }

        fun release() {
            synchronized(playbackLock) {
                val activeTrack = track
                track = null
                activeTrack?.runCatching {
                    pause()
                    flush()
                    release()
                }
                focusRequest?.let(audioManager::abandonAudioFocusRequest)
                focusRequest = null
            }
        }
    }
}
