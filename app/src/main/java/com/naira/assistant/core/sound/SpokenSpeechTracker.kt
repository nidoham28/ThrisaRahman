package com.naira.assistant.core.sound

/**
 * Decides which slice of a streaming assistant reply should be spoken next.
 *
 * The reply streams into a single chat bubble whose text grows in place, so the
 * tracker keeps an index into that text and hands out one complete sentence at a
 * time. Keeping this logic separate from the voice loop makes the pacing rules
 * unit testable.
 *
 * The bubble is not guaranteed to only grow: a re-sent turn, a context
 * compaction, or a refreshed error bubble can replace its text. In that case the
 * previous index no longer describes what was already heard, and speaking from
 * it would replay audio the user has already listened to - so the tracker detects
 * the replacement and restarts from the beginning of the new text.
 */
internal class SpokenSpeechTracker(
    /** Shortest utterance worth a separate engine request. */
    private val minChunkLength: Int = DEFAULT_MIN_CHUNK,
    private val sentenceEnds: String = DEFAULT_SENTENCE_ENDS,
) {
    /** End index (exclusive) of the text already voiced. */
    private var spoken = 0

    /** The exact prefix that was voiced; identifies the bubble currently tracked. */
    private var spokenPrefix = ""

    /** True when [text] contains speech that has not been spoken yet. */
    fun hasNew(text: String, done: Boolean): Boolean {
        if (done) return true
        if (!isSameBubble(text)) return true
        return sentenceEnd(text, spoken) > spoken
    }

    /**
     * Reserves and returns the next span to speak, or `null` when nothing is left
     * (the final text is exhausted or shorter than what was already spoken).
     */
    fun next(text: String, done: Boolean): Span? {
        if (!isSameBubble(text)) {
            spoken = 0
            spokenPrefix = ""
        }
        val from = minOf(spoken, text.length)
        val to = if (done) text.length else sentenceEnd(text, from)
        if (to <= from) return null
        spoken = to
        spokenPrefix = text.substring(0, to)
        return Span(from, to)
    }

    /** Looks at the following span without consuming it, for audio prefetching. */
    fun peek(text: String, done: Boolean): Span? {
        if (!isSameBubble(text)) return null
        val from = minOf(spoken, text.length)
        val to = if (done) text.length else sentenceEnd(text, from)
        return if (to <= from) null else Span(from, to)
    }

    private fun isSameBubble(text: String): Boolean = text.startsWith(spokenPrefix)

    /**
     * Index just past the last complete sentence in [text] at or after [from];
     * [from] when no complete sentence is available yet.
     */
    private fun sentenceEnd(text: String, from: Int): Int {
        var index = text.length - 1
        while (index >= from) {
            val char = text[index]
            val terminal = char == '\n' ||
                (char in sentenceEnds && index + 1 < text.length && text[index + 1].isWhitespace())
            if (terminal && index + 1 - from >= minChunkLength) return index + 1
            index--
        }
        return from
    }

    /** Half-open character range of the chat bubble text to speak. */
    data class Span(val from: Int, val to: Int)

    companion object {
        const val DEFAULT_MIN_CHUNK = 24
        const val DEFAULT_SENTENCE_ENDS = ".!?।…"
    }
}
