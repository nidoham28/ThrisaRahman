package com.naira.assistant.sandbox.download

import kotlin.math.roundToInt

/**
 * Progress of one terminal operation: a transfer, extraction or package download.
 * [fraction] is in 0f..1f while the total is known and null when it is not (show an
 * indeterminate bar then). [downloadedBytes] and [totalBytes] are filled when the source
 * reports sizes.
 */
data class DownloadProgress(
    val fraction: Float?,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
) {
    /** Whole percent in 0..100, or null when [fraction] is unknown. */
    val percent: Int?
        get() = fraction?.let { (it * 100f).roundToInt().coerceIn(0, 100) }
}
