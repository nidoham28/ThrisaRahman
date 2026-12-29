package com.naira.assistant.presentation.terminal.ui

/** Human-readable byte count for download progress labels (binary units, one decimal). */
internal fun formatByteCount(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    val kib = 1024.0
    val mib = kib * 1024.0
    val gib = mib * 1024.0
    return when {
        bytes >= gib -> "${"%.2f".format(bytes / gib)} GB"
        bytes >= mib -> "${"%.1f".format(bytes / mib)} MB"
        bytes >= 1024L -> "${"%.0f".format(bytes / kib)} KB"
        else -> "$bytes B"
    }
}

/** "1.5 MB / 3.7 MB" when both sizes are known, otherwise only the downloaded side or nothing. */
internal fun formatTransferProgress(downloadedBytes: Long, totalBytes: Long?): String? = when {
    totalBytes != null && totalBytes > 0L ->
        "${formatByteCount(downloadedBytes)} / ${formatByteCount(totalBytes)}"
    downloadedBytes > 0L -> formatByteCount(downloadedBytes)
    else -> null
}
