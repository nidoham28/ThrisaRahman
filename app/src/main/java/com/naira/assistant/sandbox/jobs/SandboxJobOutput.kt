package com.naira.assistant.sandbox.jobs

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits

/** A UTF-8 byte ring retains the tail without retaining or rewriting an unbounded transcript. */
internal class SandboxJobOutput(initial: String = "", total: Long = 0) {
    private val bytes = ByteArray(ShellLimits.COMMAND_OUTPUT_MAX_BYTES)
    private var start = 0
    private var size = 0
    var totalBytes = 0L
        private set
    val truncated: Boolean get() = totalBytes > size

    init {
        append(initial)
        totalBytes = maxOf(totalBytes, total)
    }

    fun append(text: String) {
        val incoming = text.toByteArray(Charsets.UTF_8)
        totalBytes += incoming.size
        if (incoming.size >= bytes.size) {
            incoming.copyInto(bytes, 0, incoming.size - bytes.size)
            start = 0
            size = bytes.size
            return
        }
        val discard = (size + incoming.size - bytes.size).coerceAtLeast(0)
        start = (start + discard) % bytes.size
        size -= discard
        val end = (start + size) % bytes.size
        val first = minOf(incoming.size, bytes.size - end)
        incoming.copyInto(bytes, end, 0, first)
        incoming.copyInto(bytes, 0, first)
        size += incoming.size
    }

    private fun textBytes(): ByteArray {
        val result = ByteArray(size)
        val first = minOf(size, bytes.size - start)
        bytes.copyInto(result, 0, start, start + first)
        bytes.copyInto(result, first, 0, size - first)
        var skip = 0
        while (skip < result.size && result[skip].toInt() and 0xc0 == 0x80) skip++
        return if (skip == 0) result else result.copyOfRange(skip, result.size)
    }

    fun text(): String = textBytes().toString(Charsets.UTF_8)
}
