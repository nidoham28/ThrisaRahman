package com.naira.assistant.sandbox.download

import java.io.File

/**
 * One file to fetch from equivalent sources in try order.
 *
 * A partial file left by a failed attempt (or a previous run using the same destination) is resumed
 * with HTTP Range when the server supports it, and verified against [expectedBytes], [expectedSha256]
 * and [validate] before it is published at [destination].
 */
internal data class DownloadRequest(
    val sources: List<String>,
    val destination: File,
    val expectedBytes: Long? = null,
    val expectedSha256: String? = null,
    val attemptsPerSource: Int = 2,
    val retryDelayMillis: (Int) -> Long = { attempt -> 300L * attempt },
    val validate: ((File) -> String?)? = null,
    val onProgress: (DownloadProgress?) -> Unit = {},
    val onLog: (String) -> Unit = {},
)
