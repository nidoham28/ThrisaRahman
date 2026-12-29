package com.naira.assistant.sandbox.download

import java.io.FilterInputStream
import java.io.InputStream

/** Reports how many bytes have been read from [input], used to show extraction progress. */
internal class ProgressInputStream(
    input: InputStream,
    private val totalBytes: Long,
    private val onProgress: (Long) -> Unit,
) : FilterInputStream(input) {
    private var readBytes = 0L
    private var lastPercent = -1

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) report(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, length)
        if (count > 0) report(count.toLong())
        return count
    }

    private fun report(count: Long) {
        readBytes += count
        if (totalBytes <= 0L) return
        val percent = ((readBytes.toDouble() / totalBytes) * 100.0).toInt().coerceIn(0, 100)
        if (percent != lastPercent) {
            lastPercent = percent
            onProgress(readBytes)
        }
    }
}
