package com.k2fsa.sherpa.onnx.mithi

/**
 * Thin JNI bridge (see `src/main/cpp/mithi_jni.c`) to eSpeak NG phonemization and the
 * bundled ONNX Runtime C API. The graph maths lives in [MithiEngine]; this object only
 * crosses the native boundary.
 */
internal object MithiNative {
    init {
        System.loadLibrary("mithi_jni")
    }

    /** Initialises eSpeak with the directory that contains `espeak-ng-data`. Returns a
     *  positive sample rate on success, or a negative value when unavailable. */
    external fun nativeEspeakInit(dataPath: String): Int

    /** Returns IPA phonemes for [text] in [language] (e.g. `en-us`, `bn`). */
    external fun nativeEspeakPhonemize(text: String, language: String): String

    /** Creates an ONNX Runtime session for [modelPath]. Returns 0 on failure. */
    external fun nativeCreateSession(modelPath: String): Long

    external fun nativeReleaseSession(handle: Long)

    /**
     * Runs one session with named tensors. Each input is a flat array whose element
     * type is described by `inputTypes` (`i` = LongArray, `f` = FloatArray, `b` = ByteArray
     * bools). Returns the requested outputs as flat FloatArrays, or null on failure.
     */
    external fun nativeRun(
        handle: Long,
        inputNames: Array<String>,
        inputTypes: Array<String>,
        inputShapes: Array<LongArray>,
        inputArrays: Array<Any>,
        outputNames: Array<String>,
    ): Array<FloatArray>?
}
