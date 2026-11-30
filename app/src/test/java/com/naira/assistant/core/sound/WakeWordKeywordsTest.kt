package com.naira.assistant.core.sound

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Guards the bundled sherpa-onnx keyword-spotting assets.
 *
 * sherpa-onnx resolves every keyword token against `tokens.txt` and calls `SHERPA_ONNX_EXIT(-1)`
 * when one is missing, which aborts the whole app process (no Kotlin exception is thrown, so the
 * foreground service cannot recover). These checks keep a typo in `keywords.txt` from shipping.
 *
 * The assets are not on the unit-test classpath, so the directory is supplied by the build:
 * `-DwakeWord.assetsDir=<path to onnx/src/main/assets/wake-word>`.
 */
class WakeWordKeywordsTest {

    private val assetsDir: File by lazy {
        File(System.getProperty(ASSETS_DIR_PROPERTY).orEmpty())
    }

    @Test
    fun `every keyword token exists in the model vocabulary`() {
        val vocabulary = readTokens()
        val keywords = readKeywords()

        assertTrue("keywords.txt should contain wake phrases", keywords.isNotEmpty())
        keywords.forEach { (label, entry) ->
            assertTrue("$label must declare at least one token", entry.tokens.isNotEmpty())
            entry.tokens.forEach { token ->
                assertTrue(
                    "$label uses token '$token', which is missing from tokens.txt",
                    vocabulary.contains(token),
                )
            }
        }
    }

    @Test
    fun `keywords do not override the automatic threshold`() {
        // A per-keyword '#threshold' wins over the global keywordsThreshold, which would silently
        // override the value the app ships with.
        readKeywords().forEach { (label, entry) ->
            assertEquals("$label must not hard-code a trigger threshold", null, entry.threshold)
        }
    }

    @Test
    fun `bundled wake phrases stay aligned with the advertised commands`() {
        val labels = readKeywords().map { (_, entry) -> entry.label }.toSet()
        assertEquals(ADVERTISED_LABELS, labels)
    }

    private data class KeywordEntry(val label: String, val tokens: List<String>, val threshold: String?)

    private fun readKeywords(): List<Pair<String, KeywordEntry>> {
        val file = File(assetsDir, KEYWORDS_FILE)
        assumeTrue("Missing $file; pass $ASSETS_DIR_PROPERTY to run this test.", file.isFile)

        return file.readLines()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .mapIndexed { index, line ->
                val tokens = mutableListOf<String>()
                var label = ""
                var threshold: String? = null
                line.split(WHITESPACE).filter(String::isNotEmpty).forEach { word ->
                    when (word.first()) {
                        ':' -> Unit
                        '#' -> threshold = word.drop(1)
                        '@' -> label = word.drop(1)
                        else -> tokens.add(word)
                    }
                }
                val name = label.ifEmpty { "keywords.txt line ${index + 1}" }
                name to KeywordEntry(label, tokens, threshold)
            }
    }

    private fun readTokens(): Set<String> {
        val file = File(assetsDir, TOKENS_FILE)
        assumeTrue("Missing $file; pass $ASSETS_DIR_PROPERTY to run this test.", file.isFile)

        return file.readLines()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map { line -> line.split(WHITESPACE).first() }
            .toSet()
    }

    private companion object {
        const val ASSETS_DIR_PROPERTY = "wakeWord.assetsDir"
        const val KEYWORDS_FILE = "keywords.txt"
        const val TOKENS_FILE = "tokens.txt"
        val WHITESPACE = Regex("\\s+")
        // Labels the app and its notification copy tell the user to say.
        val ADVERTISED_LABELS = setOf("HEY_ASSISTANT", "HELLO_ASSISTANT", "WAKEUP_ASSISTANT")
    }
}
