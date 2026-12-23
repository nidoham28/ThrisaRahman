// Native bridge for the Mithi Tiny offline TTS engine (Oomni, Apache-2.0).
//
// Two small, dependency-light surfaces:
//   1. eSpeak NG phonemization (text -> IPA string) for the languages Mithi speaks.
//   2. A generic ONNX Runtime session runner (named tensors in, named float tensors out)
//      backed by the libonnxruntime.so already bundled for sherpa-onnx.
//
// The Mithi graph pipeline itself lives in Kotlin (MithiEngine.kt) so the sampler and
// model maths stay readable and unit-testable; this file only touches native memory.

#include <jni.h>
#include <android/log.h>
#include <pthread.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "onnxruntime_c_api.h"
#include "speak_lib.h"

#define TAG "MithiJni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

// ------------------------------------------------------------------ eSpeak

static pthread_mutex_t g_espeak_lock = PTHREAD_MUTEX_INITIALIZER;
static bool g_espeak_ready = false;

JNIEXPORT jint JNICALL
Java_com_k2fsa_sherpa_onnx_mithi_MithiNative_nativeEspeakInit(
    JNIEnv *env, jclass clazz, jstring dataPath) {
    (void)clazz;
    if (dataPath == NULL) return -1;
    const char *path = (*env)->GetStringUTFChars(env, dataPath, NULL);
    if (path == NULL) return -1;

    pthread_mutex_lock(&g_espeak_lock);
    int rate = -1;
    if (!g_espeak_ready) {
        rate = espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, path,
                                 espeakINITIALIZE_DONT_EXIT);
        if (rate > 0) {
            g_espeak_ready = true;
        } else {
            LOGE("eSpeak init failed (rate=%d, data=%s)", rate, path);
        }
    } else {
        rate = 22050;
    }
    pthread_mutex_unlock(&g_espeak_lock);

    (*env)->ReleaseStringUTFChars(env, dataPath, path);
    return rate;
}

// Returns IPA phonemes for `text` in `language` (e.g. "en-us", "bn", "hi"), or "".
JNIEXPORT jstring JNICALL
Java_com_k2fsa_sherpa_onnx_mithi_MithiNative_nativeEspeakPhonemize(
    JNIEnv *env, jclass clazz, jstring text, jstring language) {
    (void)clazz;
    if (text == NULL || language == NULL) return (*env)->NewStringUTF(env, "");
    const char *c_text = (*env)->GetStringUTFChars(env, text, NULL);
    const char *c_lang = (*env)->GetStringUTFChars(env, language, NULL);
    if (c_text == NULL || c_lang == NULL) {
        if (c_text) (*env)->ReleaseStringUTFChars(env, text, c_text);
        if (c_lang) (*env)->ReleaseStringUTFChars(env, language, c_lang);
        return (*env)->NewStringUTF(env, "");
    }

    pthread_mutex_lock(&g_espeak_lock);
    if (!g_espeak_ready) {
        pthread_mutex_unlock(&g_espeak_lock);
        (*env)->ReleaseStringUTFChars(env, text, c_text);
        (*env)->ReleaseStringUTFChars(env, language, c_lang);
        return (*env)->NewStringUTF(env, "");
    }

    // Prefer an explicit voice name; fall back to matching the language tag.
    espeak_ERROR voice_result = espeak_SetVoiceByName(c_lang);
    if (voice_result != EE_OK) {
        espeak_VOICE criteria;
        memset(&criteria, 0, sizeof(criteria));
        criteria.languages = c_lang;
        const espeak_VOICE **matches = espeak_ListVoices(&criteria);
        if (matches != NULL && matches[0] != NULL) {
            voice_result = espeak_SetVoiceByProperties(&criteria);
        }
    }

    char buffer[16384];
    buffer[0] = '\0';
    if (voice_result == EE_OK) {
        size_t current_len = 0;
        const void *text_ptr = c_text;
        while (text_ptr != NULL) {
            const char *phonemes = espeak_TextToPhonemes(
                &text_ptr, espeakCHARS_UTF8,
                espeakPHONEMES_IPA | espeakPHONEMES_TIE | ('^' << 8));
            if (phonemes == NULL || phonemes[0] == '\0') break;
            size_t len = strlen(phonemes);
            if (current_len > 0 && current_len + len + 2 < sizeof(buffer)) {
                buffer[current_len++] = ' ';
            }
            if (current_len + len + 1 < sizeof(buffer)) {
                memcpy(buffer + current_len, phonemes, len);
                current_len += len;
                buffer[current_len] = '\0';
            } else {
                break;
            }
        }
    } else {
        LOGE("eSpeak could not select voice '%s' (%d)", c_lang, (int)voice_result);
    }
    pthread_mutex_unlock(&g_espeak_lock);

    (*env)->ReleaseStringUTFChars(env, text, c_text);
    (*env)->ReleaseStringUTFChars(env, language, c_lang);
    return (*env)->NewStringUTF(env, buffer);
}

// ------------------------------------------------------------------ ONNX Runtime

static const OrtApi *g_ort = NULL;
static OrtEnv *g_env = NULL;
static pthread_mutex_t g_ort_lock = PTHREAD_MUTEX_INITIALIZER;
static bool g_ort_ready = false;

static bool ensure_ort(void) {
    if (g_ort_ready) return true;
    const OrtApiBase *base = OrtGetApiBase();
    if (base == NULL) return false;
    g_ort = base->GetApi(ORT_API_VERSION);
    if (g_ort == NULL) return false;
    OrtStatus *status = g_ort->CreateEnv(ORT_LOGGING_LEVEL_ERROR, "naira_mithi", &g_env);
    if (status != NULL) {
        LOGE("ORT CreateEnv failed: %s", g_ort->GetErrorMessage(status));
        g_ort->ReleaseStatus(status);
        return false;
    }
    g_ort_ready = true;
    return true;
}

static void throw_ort(JNIEnv *env, OrtStatus *status, const char *where) {
    const char *msg = status != NULL ? g_ort->GetErrorMessage(status) : "unknown";
    LOGE("%s failed: %s", where, msg);
    if (status != NULL) g_ort->ReleaseStatus(status);
    if (!(*env)->ExceptionCheck(env)) {
        (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"), msg);
    }
}

JNIEXPORT jlong JNICALL
Java_com_k2fsa_sherpa_onnx_mithi_MithiNative_nativeCreateSession(
    JNIEnv *env, jclass clazz, jstring modelPath) {
    (void)clazz;
    if (modelPath == NULL) return 0;
    const char *path = (*env)->GetStringUTFChars(env, modelPath, NULL);
    if (path == NULL) return 0;

    pthread_mutex_lock(&g_ort_lock);
    if (!ensure_ort()) {
        pthread_mutex_unlock(&g_ort_lock);
        (*env)->ReleaseStringUTFChars(env, modelPath, path);
        (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"),
                         "ONNX Runtime is unavailable");
        return 0;
    }

    OrtSessionOptions *options = NULL;
    OrtSession *session = NULL;
    OrtStatus *status = g_ort->CreateSessionOptions(&options);
    if (status != NULL) {
        throw_ort(env, status, "CreateSessionOptions");
    } else {
        // Oomni disables graph fusion on ARM for these mixed-quant graphs.
        status = g_ort->SetSessionGraphOptimizationLevel(options, ORT_DISABLE_ALL);
        if (status == NULL) {
            status = g_ort->SetIntraOpNumThreads(options, 4);
        }
        if (status != NULL) {
            throw_ort(env, status, "ConfigureSession");
        } else {
            status = g_ort->CreateSession(g_env, path, options, &session);
        }
        if (status != NULL) {
            throw_ort(env, status, "CreateSession");
            session = NULL;
        }
        g_ort->ReleaseSessionOptions(options);
    }
    pthread_mutex_unlock(&g_ort_lock);
    (*env)->ReleaseStringUTFChars(env, modelPath, path);
    return (jlong)(intptr_t)session;
}

JNIEXPORT void JNICALL
Java_com_k2fsa_sherpa_onnx_mithi_MithiNative_nativeReleaseSession(
    JNIEnv *env, jclass clazz, jlong handle) {
    (void)env;
    (void)clazz;
    if (handle == 0) return;
    pthread_mutex_lock(&g_ort_lock);
    if (g_ort_ready) {
        g_ort->ReleaseSession((OrtSession *)(intptr_t)handle);
    }
    pthread_mutex_unlock(&g_ort_lock);
}

// Runs one session. Inputs are flat typed arrays: int64[] (`i`), float[] (`f`) and
// boolean[] (`b`, encoded as 0/1 bytes). Output names are requested explicitly.
//
// Returns a jobjectArray of float[] in the order of outputNames; throws on error.
JNIEXPORT jobjectArray JNICALL
Java_com_k2fsa_sherpa_onnx_mithi_MithiNative_nativeRun(
    JNIEnv *env, jclass clazz, jlong handle,
    jobjectArray inputNames, jobjectArray inputTypes, jobjectArray inputShapes,
    jobjectArray inputArrays,
    jobjectArray outputNames) {
    (void)clazz;
    if (handle == 0) return NULL;
    pthread_mutex_lock(&g_ort_lock);
    if (!g_ort_ready) {
        pthread_mutex_unlock(&g_ort_lock);
        (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"),
                         "ONNX Runtime is unavailable");
        return NULL;
    }

    OrtSession *session = (OrtSession *)(intptr_t)handle;
    OrtMemoryInfo *memory_info = NULL;
    OrtStatus *status = g_ort->CreateCpuMemoryInfo(
        OrtArenaAllocator, OrtMemTypeDefault, &memory_info);
    if (status != NULL) {
        throw_ort(env, status, "CreateCpuMemoryInfo");
        pthread_mutex_unlock(&g_ort_lock);
        return NULL;
    }

    jsize input_count = (*env)->GetArrayLength(env, inputNames);
    jsize output_count = (*env)->GetArrayLength(env, outputNames);

    const char **c_input_names = (const char **)calloc((size_t)input_count, sizeof(char *));
    const char **c_output_names = (const char **)calloc((size_t)output_count, sizeof(char *));
    OrtValue **inputs = (OrtValue **)calloc((size_t)input_count, sizeof(OrtValue *));
    OrtValue **outputs = (OrtValue **)calloc((size_t)output_count, sizeof(OrtValue *));
    void **buffers = (void **)calloc((size_t)input_count, sizeof(void *));
    int64_t **shapes = (int64_t **)calloc((size_t)input_count, sizeof(int64_t *));
    jobjectArray result = NULL;
    bool ok = true;

    for (jsize i = 0; ok && i < input_count; i++) {
        jstring name = (jstring)(*env)->GetObjectArrayElement(env, inputNames, i);
        jstring type = (jstring)(*env)->GetObjectArrayElement(env, inputTypes, i);
        jlongArray shape_arr = (jlongArray)(*env)->GetObjectArrayElement(env, inputShapes, i);
        const char *type_chars = (*env)->GetStringUTFChars(env, type, NULL);
        const char *name_chars = (*env)->GetStringUTFChars(env, name, NULL);
        c_input_names[i] = strdup(name_chars);
        (*env)->ReleaseStringUTFChars(env, name, name_chars);

        jsize rank = (*env)->GetArrayLength(env, shape_arr);
        int64_t *shape = (int64_t *)calloc((size_t)rank, sizeof(int64_t));
        jlong *jshape = (jlong *)malloc(sizeof(jlong) * (size_t)rank);
        (*env)->GetLongArrayRegion(env, shape_arr, 0, rank, jshape);
        size_t elements = 1;
        for (jsize d = 0; d < rank; d++) {
            shape[d] = (int64_t)jshape[d];
            elements *= (size_t)shape[d];
        }
        free(jshape);
        shapes[i] = shape;

        ONNXTensorElementDataType element_type;
        size_t data_len;
        if (strcmp(type_chars, "i") == 0) {
            element_type = ONNX_TENSOR_ELEMENT_DATA_TYPE_INT64;
            data_len = elements * sizeof(int64_t);
            buffers[i] = malloc(data_len > 0 ? data_len : 1);
            jlongArray arr = (jlongArray)(*env)->GetObjectArrayElement(env, inputArrays, i);
            (*env)->GetLongArrayRegion(env, arr, 0, (jsize)elements, (jlong *)buffers[i]);
            (*env)->DeleteLocalRef(env, arr);
        } else if (strcmp(type_chars, "f") == 0) {
            element_type = ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT;
            data_len = elements * sizeof(float);
            buffers[i] = malloc(data_len > 0 ? data_len : 1);
            jfloatArray arr = (jfloatArray)(*env)->GetObjectArrayElement(env, inputArrays, i);
            (*env)->GetFloatArrayRegion(env, arr, 0, (jsize)elements, (float *)buffers[i]);
            (*env)->DeleteLocalRef(env, arr);
        } else if (strcmp(type_chars, "b") == 0) {
            element_type = ONNX_TENSOR_ELEMENT_DATA_TYPE_BOOL;
            data_len = elements * sizeof(bool);
            buffers[i] = malloc(data_len > 0 ? data_len : 1);
            jbyteArray arr = (jbyteArray)(*env)->GetObjectArrayElement(env, inputArrays, i);
            jbyte *bytes = (jbyte *)malloc(elements > 0 ? elements : 1);
            (*env)->GetByteArrayRegion(env, arr, 0, (jsize)elements, bytes);
            for (size_t b = 0; b < elements; b++) ((bool *)buffers[i])[b] = bytes[b] != 0;
            free(bytes);
            (*env)->DeleteLocalRef(env, arr);
        } else {
            ok = false;
        }
        (*env)->ReleaseStringUTFChars(env, type, type_chars);

        if (ok) {
            status = g_ort->CreateTensorWithDataAsOrtValue(
                memory_info, buffers[i], data_len, shape, (size_t)rank, element_type, &inputs[i]);
            if (status != NULL) {
                throw_ort(env, status, "CreateTensorWithDataAsOrtValue");
                ok = false;
            }
        }

        (*env)->DeleteLocalRef(env, name);
        (*env)->DeleteLocalRef(env, type);
        (*env)->DeleteLocalRef(env, shape_arr);
    }

    if (ok) {
        for (jsize i = 0; i < output_count; i++) {
            jstring name = (jstring)(*env)->GetObjectArrayElement(env, outputNames, i);
            const char *name_chars = (*env)->GetStringUTFChars(env, name, NULL);
            c_output_names[i] = strdup(name_chars);
            (*env)->ReleaseStringUTFChars(env, name, name_chars);
            (*env)->DeleteLocalRef(env, name);
        }

        status = g_ort->Run(
            session, NULL,
            c_input_names, (const OrtValue *const *)inputs, (size_t)input_count,
            c_output_names, (size_t)output_count, outputs);
        if (status != NULL) {
            throw_ort(env, status, "Run");
            ok = false;
        }
    }

    if (ok) {
        jclass float_array_class = (*env)->FindClass(env, "[F");
        result = (*env)->NewObjectArray(env, output_count, float_array_class, NULL);
        for (jsize i = 0; ok && i < output_count; i++) {
            OrtTensorTypeAndShapeInfo *info = NULL;
            status = g_ort->GetTensorTypeAndShape(outputs[i], &info);
            if (status != NULL) {
                throw_ort(env, status, "GetTensorTypeAndShape");
                ok = false;
                break;
            }
            size_t count = 0;
            status = g_ort->GetTensorShapeElementCount(info, &count);
            g_ort->ReleaseTensorTypeAndShapeInfo(info);
            if (status != NULL) {
                throw_ort(env, status, "GetTensorShapeElementCount");
                ok = false;
                break;
            }

            void *data = NULL;
            status = g_ort->GetTensorMutableData(outputs[i], &data);
            if (status != NULL) {
                throw_ort(env, status, "GetTensorMutableData");
                ok = false;
                break;
            }
            jfloatArray out = (*env)->NewFloatArray(env, (jsize)count);
            (*env)->SetFloatArrayRegion(env, out, 0, (jsize)count, (const jfloat *)data);
            (*env)->SetObjectArrayElement(env, result, i, out);
            (*env)->DeleteLocalRef(env, out);
        }
    }

    for (jsize i = 0; i < input_count; i++) {
        if (inputs[i] != NULL) g_ort->ReleaseValue(inputs[i]);
        free(buffers[i]);
        free(shapes[i]);
        free((void *)c_input_names[i]);
    }
    for (jsize i = 0; i < output_count; i++) {
        if (outputs[i] != NULL) g_ort->ReleaseValue(outputs[i]);
        free((void *)c_output_names[i]);
    }
    free(inputs);
    free(outputs);
    free(buffers);
    free(shapes);
    free(c_input_names);
    free(c_output_names);
    g_ort->ReleaseMemoryInfo(memory_info);
    pthread_mutex_unlock(&g_ort_lock);

    if (!ok) {
        if (!(*env)->ExceptionCheck(env)) {
            (*env)->ThrowNew(env, (*env)->FindClass(env, "java/lang/IllegalStateException"),
                             "ONNX Runtime run failed");
        }
        return NULL;
    }
    return result;
}
