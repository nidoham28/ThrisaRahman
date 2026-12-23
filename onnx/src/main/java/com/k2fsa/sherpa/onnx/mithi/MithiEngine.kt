package com.k2fsa.sherpa.onnx.mithi

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.InputStream
import java.text.Normalizer
import java.util.Random
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt

/**
 * Offline TTS engine for **Mithi Tiny** (Oomni, Apache-2.0) with the female voice **Charvi**.
 *
 * Pipeline (per sentence, mirroring the reference mobile graph):
 *   text -> eSpeak IPA -> phoneme ids -> word_encoder -> reader -> writer_mem
 *        -> autoregressive writer_kv + depth sampler -> decoder -> 24 kHz float audio.
 *
 * All ONNX sessions run through [MithiNative] against the `libonnxruntime.so` already
 * shipped in this module, so no extra runtime dependency is needed.
 */
class MithiEngine(private val context: Context) {
    companion object {
        private const val TAG = "MithiEngine"
        const val SAMPLE_RATE = 24000
        const val DEFAULT_VOICE = "charvi"
        const val DEFAULT_LANGUAGE = "en"
        val LANGUAGES = listOf("en", "bn", "hi", "gu", "kn", "ml", "mr", "or", "pa", "ta", "te")

        /** Extracts the bundled `mithi_tiny` and `espeak-ng-data` assets into filesDir once. */
        @Synchronized
        fun ensureAssets(context: Context): File {
            val root = File(context.filesDir, "mithi_tiny_bank")
            val marker = File(root, ".ready")
            if (marker.isFile && File(root, "config.json").isFile) return root
            val tmp = File(context.filesDir, "mithi_tiny_bank.tmp")
            tmp.deleteRecursively()
            tmp.mkdirs()
            val assetFiles = context.assets.list("mithi_tiny").orEmpty().filter { it.isNotEmpty() }
            require(assetFiles.isNotEmpty()) { "Bundled Mithi Tiny assets are missing" }
            for (name in assetFiles) {
                val dest = File(tmp, name.removeSuffix(".gz"))
                context.assets.open("mithi_tiny/$name").use { raw ->
                    val input: InputStream = if (name.endsWith(".gz")) GZIPInputStream(raw) else raw
                    input.use { src ->
                        dest.outputStream().use { out -> src.copyTo(out, 65536) }
                    }
                }
            }
            val espeakTarget = File(context.filesDir, "espeak-ng-data")
            if (!File(espeakTarget, "phontab").isFile) {
                copyAssetTree(context, "espeak-ng-data", context.filesDir)
            }
            root.deleteRecursively()
            require(tmp.renameTo(root)) { "Could not install Mithi Tiny assets" }
            marker.writeText("ok")
            return root
        }

        private fun copyAssetTree(context: Context, assetPath: String, destRoot: File) {
            val children = context.assets.list(assetPath).orEmpty()
            if (children.isEmpty()) {
                val dest = File(destRoot, assetPath)
                dest.parentFile?.mkdirs()
                context.assets.open(assetPath).use { input ->
                    dest.outputStream().use { out -> input.copyTo(out, 65536) }
                }
                return
            }
            for (child in children) copyAssetTree(context, "$assetPath/$child", destRoot)
        }
    }

    /** One named tensor: element type tag (`i`/`f`/`b`), flat payload and shape. */
    private class Input(val type: String, val data: Any, val shape: LongArray)

    private var bankDir: File? = null
    private var meta: JsonObject? = null
    private var voices: JsonObject? = null
    private var vocab: Map<String, Int> = emptyMap()
    private var depth: MithiDepth? = null
    private val graphs = mutableMapOf<String, Long>()
    private val phonemizer = MithiPhonemizer()
    @Volatile private var stopped = false
    @Volatile private var espeakReady = false

    val isInitialized: Boolean get() = graphs.size == 5

    @Synchronized
    fun initialize() {
        if (isInitialized) return
        val dir = ensureAssets(context)
        bankDir = dir
        val cfg = MithiJson.parse(File(dir, "config.json").readText())
        vocab = cfg.obj("kokoro").obj("vocab").entries.associate { (k, v) ->
            k to (v as JsonPrimitive).content.toInt()
        }
        meta = MithiJson.parse(File(dir, "mithi.json").readText())
        voices = MithiJson.parse(File(dir, "voices.json").readText())
        depth = MithiDepth(dir, meta!!)
        if (!espeakReady) {
            val rate = MithiNative.nativeEspeakInit(context.filesDir.absolutePath)
            espeakReady = rate > 0
            require(espeakReady) { "eSpeak NG phonemizer could not be initialized" }
        }
        try {
            for (name in listOf("word_encoder", "reader", "writer_mem", "writer_kv", "decoder")) {
                val handle = MithiNative.nativeCreateSession(File(dir, "$name.onnx").absolutePath)
                require(handle != 0L) { "Could not open Mithi graph $name" }
                graphs[name] = handle
            }
        } catch (t: Throwable) {
            release()
            throw t
        }
        Log.i(TAG, "Mithi Tiny ready (charvi, $SAMPLE_RATE Hz)")
    }

    @Synchronized
    fun release() {
        stopped = true
        graphs.values.forEach { handle ->
            try {
                MithiNative.nativeReleaseSession(handle)
            } catch (_: Throwable) {
                // Best-effort cleanup during shutdown.
            }
        }
        graphs.clear()
    }

    fun stop() {
        stopped = true
    }

    /**
     * Synthesizes [text] into mono float samples at [SAMPLE_RATE] (range -1..1).
     * [language] must be one of [LANGUAGES]; [voice] is `charvi` (default) or `satvik`.
     */
    fun synthesize(
        text: String,
        language: String = DEFAULT_LANGUAGE,
        voice: String = DEFAULT_VOICE,
        speed: Float = 1f,
    ): FloatArray {
        initialize()
        stopped = false
        val meta = meta ?: error("Mithi is not initialized")
        val depth = depth ?: error("Mithi is not initialized")
        val voices = voices ?: error("Mithi is not initialized")

        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace('।', '.')
            .replace('॥', '.')
        val langs = meta.arr("writer_langs").strings()
        val langIdx = langs.indexOf(language).let { if (it >= 0) it else langs.indexOf("en") }
        val langCode = langs.getOrElse(langIdx) { "en" }
        val pauses = meta.arr("pause_ids").ints().toSet()
        val breath = meta.int("breath_id")
        val speakers = meta.arr("voices").strings()
        require(voice in speakers) { "Unknown Mithi voice: $voice" }
        val config = meta.obj("inference")
        val d = 192
        val layers = 2
        val heads = 4
        val headDim = d / heads

        val allAudio = ArrayList<FloatArray>()
        for (sentence in normalized.split(Regex("""(?<=[.!?])\s+"""))) {
            var rest = sentence.trim()
            while (rest.isNotEmpty()) {
                if (stopped) return concatenate(allAudio)
                val cut =
                    if (rest.length <= 120) rest.length
                    else rest.lastIndexOf(' ', 120).takeIf { it > 0 } ?: 120
                val piece = rest.take(cut)
                rest = rest.drop(cut).trimStart()
                val ws = piece.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
                val phones = phonemizer.phonemize(piece, langCode)
                val ids = buildList {
                    add(0)
                    phones.forEach { c -> vocab[c.toString()]?.let { add(it) } }
                    add(0)
                }
                require(ids.size in 3..404) { "No readable phonemes or sentence too long" }
                val n = ids.size

                var last = -1
                var inside = false
                val owners = IntArray(n) { i ->
                    val token = ids[i]
                    when {
                        i == 0 || i == n - 1 || token == 16 -> {
                            inside = false
                            -1
                        }
                        token in 1..15 -> last
                        else -> {
                            if (!inside) last++
                            inside = true
                            last
                        }
                    }
                }
                val (wv, has) = vectors(ws, owners, last + 1, langIdx)
                val h = run(
                    "reader",
                    linkedMapOf(
                        "enc_ids" to Input("i", ids.map { it.toLong() }.toLongArray(), longArrayOf(1, n.toLong())),
                        "word_vec" to Input("f", wv, longArrayOf(1, n.toLong(), (wv.size / n).toLong())),
                        "has_word" to Input("b", has, longArrayOf(1, n.toLong())),
                        "spk" to Input("i", longArrayOf(speakers.indexOf(voice).coerceAtLeast(0).toLong()), longArrayOf(1)),
                        "lang" to Input("i", longArrayOf(langIdx.toLong()), longArrayOf(1)),
                    ),
                    listOf("H"),
                ).single()
                val memOutputs = run(
                    "writer_mem",
                    linkedMapOf("H" to Input("f", h, longArrayOf(1, n.toLong(), d.toLong()))),
                    listOf("mem_k", "mem_v"),
                )
                val mk = memOutputs[0]
                val mv = memOutputs[1]

                var pk = FloatArray(0)
                var pv = FloatArray(0)
                val rows = mutableListOf<LongArray>()
                val dec = mutableListOf<Long>()
                var pitch = meta.int("REF_P")
                var energy = meta.int("REF_E")
                val random = Random(config.optLong("seed", 0))
                val queue = ArrayDeque<Pair<Int, Int>>()
                ids.forEachIndexed { i, t -> queue.addLast(t to i) }
                while (queue.isNotEmpty()) {
                    if (stopped) return concatenate(allAudio)
                    val (t, i) = queue.removeFirst()
                    val p = rows.size
                    require(p < 820) { "Sentence produced too many frames" }
                    val kvOutputs = run(
                        "writer_kv",
                        linkedMapOf(
                            "hrow" to Input("f", h.copyOfRange(i * d, (i + 1) * d), longArrayOf(1, 1, d.toLong())),
                            "dec_id" to Input("i", longArrayOf(t.toLong()), longArrayOf(1, 1)),
                            "prev" to Input("i", rows.lastOrNull() ?: LongArray(13), longArrayOf(1, 13)),
                            "first" to Input("f", floatArrayOf(if (p == 0) 1f else 0f), longArrayOf(1)),
                            "past_k" to Input("f", pk, longArrayOf(layers.toLong(), 1, heads.toLong(), p.toLong(), headDim.toLong())),
                            "past_v" to Input("f", pv, longArrayOf(layers.toLong(), 1, heads.toLong(), p.toLong(), headDim.toLong())),
                            "mem_k" to Input("f", mk, longArrayOf(layers.toLong(), 1, heads.toLong(), n.toLong(), headDim.toLong())),
                            "mem_v" to Input("f", mv, longArrayOf(layers.toLong(), 1, heads.toLong(), n.toLong(), headDim.toLong())),
                        ),
                        listOf("h", "present_k", "present_v"),
                    )
                    val acc = kvOutputs[0]
                    pk = kvOutputs[1]
                    pv = kvOutputs[2]
                    val row = depth.sampleCodes(
                        acc,
                        t in pauses && t != breath && queue.isNotEmpty(),
                        pitch,
                        energy,
                        random,
                    )
                    rows += row
                    dec += t.toLong()
                    if (row[1] == 1L) pitch = row[8].toInt()
                    energy = row[11].toInt()
                    if (row[12] == 1L) queue.addFirst(breath to i)
                }

                val clampedSpeed = speed.coerceIn(0.25f, 4f)
                var carry = 0f
                val dur = IntArray(rows.size) { i ->
                    val raw = rows[i][0].toInt()
                    val x =
                        (if (i == 0 || i == rows.lastIndex) minOf(raw, config.int("edge_max"))
                        else raw) / clampedSpeed + carry
                    val y = x.roundToInt().coerceAtLeast(0)
                    carry = x - y
                    y
                }
                val frames = dur.sum()
                require(frames in 1..1200) { "Unsupported sentence length" }
                val (f0, en) = depth.prosody(rows, dur)
                val aln = FloatArray(rows.size * frames)
                var pos = 0
                for (i in dur.indices) repeat(dur[i]) { aln[i * frames + pos++] = 1f }
                if (stopped) return concatenate(allAudio)
                val style = (voices.getValue(voice) as JsonArray).let { bank ->
                    FloatArray(128) { (bank[it] as JsonPrimitive).content.toFloat() }
                }
                val audio = run(
                    "decoder",
                    linkedMapOf(
                        "ids" to Input("i", dec.toLongArray(), longArrayOf(1, dec.size.toLong())),
                        "aln" to Input("f", aln, longArrayOf(1, dec.size.toLong(), frames.toLong())),
                        "f0" to Input("f", f0, longArrayOf(1, f0.size.toLong())),
                        "en" to Input("f", en, longArrayOf(1, en.size.toLong())),
                        "style" to Input("f", style, longArrayOf(1, 128)),
                    ),
                    listOf("audio"),
                ).single()
                require(audio.isNotEmpty() && audio.all { it.isFinite() }) { "Mithi produced no audio" }
                allAudio += audio
            }
        }
        return concatenate(allAudio)
    }

    private fun vectors(
        ws: List<String>,
        owners: IntArray,
        groups: Int,
        lang: Int,
    ): Pair<FloatArray, ByteArray> {
        val meta = meta ?: error("Mithi is not initialized")
        val d = meta.optInt("word_dim", 192)
        val aligned = FloatArray(owners.size * d)
        val has = ByteArray(owners.size)
        if (groups != ws.size || ws.isEmpty()) return aligned to has
        val cfg = meta.obj("word_encoder")
        val chars = cfg.arr("chars").strings()
        val charMap = chars.withIndex().associate { it.value to (it.index + 2).toLong() }
        val maxChars = cfg.int("max_chars")
        val cps = ws.map { it.codePoints().limit(maxChars.toLong()).toArray() }
        val maxLen = cps.maxOf { it.size }.coerceAtLeast(1)
        val charIds = LongArray(ws.size * maxLen) { cfg.long("pad") }
        for ((i, w) in cps.withIndex()) w.forEachIndexed { j, c ->
            charIds[i * maxLen + j] =
                charMap[String(Character.toChars(c))] ?: cfg.long("unk")
        }
        val vec = run(
            "word_encoder",
            linkedMapOf(
                "chars" to Input("i", charIds, longArrayOf(1, ws.size.toLong(), maxLen.toLong())),
                "word_mask" to Input("b", ByteArray(ws.size) { 1 }, longArrayOf(1, ws.size.toLong())),
                "lang" to Input("i", longArrayOf(lang.toLong()), longArrayOf(1)),
            ),
            listOf("vec"),
        ).single()
        owners.forEachIndexed { i, w ->
            if (w >= 0) has[i] = 1
            val offset = maxOf(w, 0) * d
            vec.copyInto(aligned, i * d, offset, offset + d)
        }
        return aligned to has
    }

    private fun run(graph: String, inputs: Map<String, Input>, outputs: List<String>): List<FloatArray> {
        val handle = graphs[graph] ?: error("Mithi graph $graph is not loaded")
        val names = inputs.keys.toTypedArray()
        val types = inputs.values.map { it.type }.toTypedArray()
        val arrays = inputs.values.map { it.data }.toTypedArray()
        val shapes = inputs.values.map { it.shape }.toTypedArray()
        return MithiNative.nativeRun(handle, names, types, shapes, arrays, outputs.toTypedArray())
            ?.toList()
            ?: error("ONNX Runtime run failed for $graph")
    }

    private fun concatenate(parts: List<FloatArray>): FloatArray {
        val total = parts.sumOf { it.size }
        val out = FloatArray(total)
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }
}
