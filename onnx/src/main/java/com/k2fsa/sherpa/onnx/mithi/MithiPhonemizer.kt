package com.k2fsa.sherpa.onnx.mithi

/**
 * Text -> IPA phonemes for the Mithi Tiny languages.
 *
 * Mithi is trained on eSpeak NG IPA output mapped into the Kokoro/Misaki inventory.
 * ASCII Latin runs are phonemized as US English regardless of the selected voice
 * language, so mixed English words inside Bengali/Hindi sentences still sound right.
 * The tiny cleanups at the end (long-lateral, barred-u, combining vertical line, tie
 * removal) match the reference frontend.
 */
internal class MithiPhonemizer {
    private companion object {
        /** Languages whose clause punctuation eSpeak drops and must be restored around. */
        val CLAUSE_LANGUAGES = setOf("hi")
    }

    private val runPattern =
        Regex("""[A-Za-z][A-Za-z']*(?:\s+[A-Za-z][A-Za-z']*)*|[,.;:!?—…“”"()]|[^A-Za-z,.;:!?—…“”"()]+""")

    fun phonemize(text: String, language: String): String {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return ""
        val pieces = runPattern.findAll(cleaned).map { it.value.trim() }.filter { it.isNotEmpty() }
        val out = pieces.map { token ->
            when {
                token.length == 1 && token[0] in ",.;:!?—…“”\"()" -> token
                token[0] in 'A'..'Z' || token[0] in 'a'..'z' ->
                    EspeakMapping.english(
                        MithiNative.nativeEspeakPhonemize(token, "en-us"),
                        british = false,
                    )
                else -> {
                    val protected = EspeakMapping.protectPunctuation(token)
                    val phonemize: (String) -> String = { part ->
                        MithiNative.nativeEspeakPhonemize(part, language)
                    }
                    val raw = if (language in CLAUSE_LANGUAGES) {
                        EspeakMapping.withClausePunctuation(protected, phonemize)
                    } else {
                        phonemize(protected)
                    }
                    EspeakMapping.restoreParens(EspeakMapping.generic(raw)).let {
                        if (language == "hi") it.replace("r.", "ɽ").replace(".", "") else it
                    }
                }
            }
        }.joinToString(" ")
        return out
            .replace(Regex("""\s+([,.;:!?])"""), "$1")
            .replace("ɭ", "l")
            .replace("ʉ", "u")
            .replace("\u0329", "")
            .replace("+", "")
            .trim()
    }
}

/**
 * eSpeak IPA -> Kokoro/Misaki phoneme inventory, ported from NekoSpeak's
 * `EspeakG2pMapping` (which follows misaki's `espeak.py` tables).
 */
internal object EspeakMapping {
    private val EN_E2M = listOf(
        "ʔˌn\u0329" to "ʔn",
        "ʔn\u0329" to "ʔn",
        "a^ɪ" to "I",
        "a^ʊ" to "W",
        "d^ʒ" to "ʤ",
        "e^ɪ" to "A",
        "e" to "A",
        "t^ʃ" to "ʧ",
        "ɔ^ɪ" to "Y",
        "ə^l" to "ᵊl",
        "ʲo" to "jo",
        "ʲə" to "jə",
        "ʲ" to "",
        "ɚ" to "əɹ",
        "r" to "ɹ",
        "x" to "k",
        "ç" to "k",
        "ɐ" to "ə",
        "ɬ" to "l",
        "\u0303" to "",
    ).sortedByDescending { it.first.length }

    private val EN_US_FIXES = listOf(
        "o^ʊ" to "O",
        "ɜːɹ" to "ɜɹ",
        "ɜː" to "ɜɹ",
        "ɪə" to "iə",
        "ː" to "",
    )

    private val GENERIC_E2M = mapOf(
        "a^ɪ" to "I",
        "a^ʊ" to "W",
        "d^z" to "ʣ",
        "d^ʒ" to "ʤ",
        "e^ɪ" to "A",
        "o^ʊ" to "O",
        "ə^ʊ" to "Q",
        "s^s" to "S",
        "t^s" to "ʦ",
        "t^ʃ" to "ʧ",
        "ɔ^ɪ" to "Y",
    )

    private val SYLLABIC_RE = Regex("(\\S)\u0329")

    fun english(raw: String, british: Boolean): String {
        if (raw.isBlank()) return ""
        var ps = raw
        for ((old, new) in EN_E2M) ps = ps.replace(old, new)
        ps = SYLLABIC_RE.replace(ps) { "ᵊ" + it.groupValues[1] }
        ps = ps.replace("\u0329", "")
        if (!british) {
            for ((old, new) in EN_US_FIXES) ps = ps.replace(old, new)
        }
        ps = ps.replace("o", "ɔ")
        ps = ps.replace("ɾ", "T").replace("ʔ", "t")
        return ps.replace("^", "")
    }

    fun generic(raw: String): String {
        if (raw.isBlank()) return ""
        var ps = raw
        for ((old, new) in GENERIC_E2M.entries.sortedBy { it.key }) ps = ps.replace(old, new)
        ps = ps.replace("^", "")
        ps = ps.replace("-", "")
        return ps
    }

    /** Angles -> curly quotes, parentheses -> angles (so eSpeak treats them as prosody). */
    fun protectPunctuation(text: String): String =
        text
            .replace("«", "\u201C")
            .replace("»", "\u201D")
            .replace("(", "«")
            .replace(")", "»")

    fun restoreParens(text: String): String = text.replace("«", "(").replace("»", ")")

    private val clauseBoundary = Regex("[!?¿¡;…।]|(?<![0-9])[:,]|[:,](?![0-9])|[.]$|[«»“”]")

    /** Keeps clause boundaries around eSpeak calls that would otherwise discard them. */
    fun withClausePunctuation(text: String, phonemize: (String) -> String): String {
        val boundaries = clauseBoundary.findAll(text).iterator()
        if (!boundaries.hasNext()) return phonemize(text)
        return buildString {
            fun segment(from: Int, to: Int) {
                if (from >= to) return
                val part = text.substring(from, to)
                if (part.isBlank()) {
                    append(part)
                    return
                }
                if (part.first().isWhitespace()) append(' ')
                append(phonemize(part.trim()))
                if (part.last().isWhitespace()) append(' ')
            }
            var start = 0
            for (match in boundaries) {
                segment(start, match.range.first)
                append(match.value)
                start = match.range.last + 1
            }
            segment(start, text.length)
        }.trim()
    }
}
