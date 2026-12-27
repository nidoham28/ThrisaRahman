package com.naira.assistant.presentation.terminal.tool.result.json

import com.naira.assistant.sandbox.SandboxSharedStorageAccess

/** Turns a raw backend failure into one readable sentence for the model; the original goes to the debug log. */
internal object ShellToolFailure {

    /**
     * Backend file-walk failures arrive as raw runtime text (for example
     * "walk: context deadline exceeded"). The tool result carries one readable sentence instead; the
     * original goes to the debug log. Known patterns get a specific cause and remedy.
     */
    fun readable(tool: String, raw: String?): String {
        val detail = raw?.trim().orEmpty()
        if (detail.isNotEmpty()) {
            // Plain JVM unit tests have no android.util.Log; logging must never mask the result.
            runCatching { android.util.Log.e("ShellToolProvider", "$tool failed: $detail") }
        }
        val lower = detail.lowercase()
        return when {
            // The sandbox already says what the user has to change; keep it instead of a generic cause.
            SandboxSharedStorageAccess.isSharedStorageRefusal(detail) -> detail
            "deadline exceeded" in lower || "timed out" in lower || "timeout" in lower ->
                "$tool failed: the server took too long to scan the files. " +
                    "Narrow the path or glob, then retry."
            "permission denied" in lower ->
                "$tool failed: the server was not allowed to read part of that tree. " +
                    "Pick a path it can read."
            else ->
                "$tool failed: an internal error interrupted the request. " +
                    "Retry once; if it keeps failing, narrow the request."
        }
    }

}
