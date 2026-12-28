package com.naira.assistant.sandbox.download

/** A completed, verified download; [sha256] is present when the request asked for it. */
internal data class DownloadResult(
    val bytes: Long,
    val sha256: String? = null,
)
