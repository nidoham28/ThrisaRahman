package com.naira.assistant.presentation.terminal.tool.result.output

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Drains the output stream of a command into a bounded, valid UTF-8 prefix. */
internal object ShellOutputReader {

    fun InputStream.readBoundedShellOutput(
        maxBytes: Int = ShellLimits.COMMAND_OUTPUT_MAX_BYTES,
    ): Pair<String, Boolean> {
        require(maxBytes >= 0)
        val retained = ByteArrayOutputStream(maxBytes.coerceAtMost(DEFAULT_BUFFER_SIZE))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var truncated = false
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            val retainedCount = minOf(count, (maxBytes - retained.size()).coerceAtLeast(0))
            if (retainedCount > 0) retained.write(buffer, 0, retainedCount)
            if (retainedCount < count) truncated = true
        }

        val bytes = retained.toByteArray()
        val completeBytes = if (truncated) completeUtf8PrefixLength(bytes) else bytes.size
        return String(bytes, 0, completeBytes, Charsets.UTF_8) to truncated
    }

    fun completeUtf8PrefixLength(bytes: ByteArray): Int {
        if (bytes.isEmpty()) return 0
        var leadIndex = bytes.lastIndex
        while (leadIndex >= 0 && bytes[leadIndex].toInt() and 0xc0 == 0x80) leadIndex -= 1
        if (leadIndex < 0) return 0
        val lead = bytes[leadIndex].toInt() and 0xff
        val expectedBytes = when {
            lead and 0x80 == 0 -> 1
            lead and 0xe0 == 0xc0 -> 2
            lead and 0xf0 == 0xe0 -> 3
            lead and 0xf8 == 0xf0 -> 4
            else -> 1
        }
        return if (bytes.size - leadIndex < expectedBytes) leadIndex else bytes.size
    }

}
