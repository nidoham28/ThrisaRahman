package me.rerere.tts.provider

import android.content.Context
import kotlinx.coroutines.flow.Flow
import me.rerere.tts.model.AudioChunk
import me.rerere.tts.model.TTSRequest

interface TTSProvider<T : TTSProviderSetting> {
    fun generateSpeech(
        context: Context,
        providerSetting: T,
        request: TTSRequest
    ): Flow<AudioChunk>

    /**
     * Optional: a prompt that teaches the AI how to add this provider's supported tone/emotion tags to the spoken text.
     *
     * Empty by default = not injected. Providers that support inline tags override this value directly in their
     * implementation class (hardcoded).
     * The content is appended to the system prompt when the text_to_speech tool is enabled.
     *
     * Note (two constraints when writing the content):
     * 1. Require the AI to put tags only in the text_to_speech tool's text parameter, never in the visible reply to the user;
     * 2. Tags must survive the cleanup pipeline: avoid `*` `_` and angle-bracket forms like `<tag>` that stripMarkdown
     *    removes, and do not include punctuation such as `。，！？…` inside tags because TextChunker would split there.
     *    Prefer square brackets.
     */
    val promptGuidance: String
        get() = ""
}
