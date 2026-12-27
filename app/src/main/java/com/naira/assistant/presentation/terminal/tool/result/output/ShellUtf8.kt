package com.naira.assistant.presentation.terminal.tool.result.output

/** Cuts text and raw bytes on UTF-8 character boundaries. */
internal object ShellUtf8 {

    fun String.shellUtf8Prefix(maxBytes: Int): String {
        if (maxBytes <= 0) return ""
        var index = 0
        var bytes = 0
        while (index < length) {
            val codePoint = Character.codePointAt(this, index)
            val nextBytes = when {
                codePoint <= 0x7f -> 1
                codePoint <= 0x7ff -> 2
                codePoint <= 0xffff -> 3
                else -> 4
            }
            if (bytes + nextBytes > maxBytes) break
            bytes += nextBytes
            index += Character.charCount(codePoint)
        }
        return substring(0, index)
    }

    /**
     * Decodes a raw file slice the same way Conch does: drop at most three leading continuation bytes
     * (the offset landed inside a rune) and, unless the slice reaches end of file, a trailing rune
     * prefix the read cut short. Invalid bytes are never trimmed, so paging by the returned byte count
     * cannot skip data or stall. Returns the decoded text and the raw bytes consumed.
     */
    fun decodeFileSlice(
        bytes: ByteArray,
        length: Int,
        reachesEndOfFile: Boolean,
    ): Pair<String, Int> {
        var start = 0
        while (start < 3 && start < length && bytes[start].toInt() and 0xc0 == 0x80) start += 1
        var end = length
        if (!reachesEndOfFile) {
            for (k in 1..minOf(3, end - start)) {
                val index = end - k
                val lead = bytes[index].toInt() and 0xff
                if (lead and 0xc0 == 0x80) continue
                val expected = when {
                    lead and 0xe0 == 0xc0 -> 2
                    lead and 0xf0 == 0xe0 -> 3
                    lead and 0xf8 == 0xf0 -> 4
                    else -> 1
                }
                if (k < expected) end = index
                break
            }
        }
        return String(bytes, start, end - start, Charsets.UTF_8) to end
    }

}
