package com.naira.assistant.ai.util

import android.util.Log
import com.naira.assistant.BuildConfig

/**
 * Prints the request body, and only does so in debug builds.
 *
 * The request body carries the base64 of every image in the history, which can be tens of MB; [body] is not
 * invoked in release builds, avoiding re-serializing the whole request just for one log line.
 */
internal inline fun logRequestBody(tag: String, name: String, body: () -> String) {
    if (BuildConfig.DEBUG) Log.i(tag, "$name: ${body()}")
}
