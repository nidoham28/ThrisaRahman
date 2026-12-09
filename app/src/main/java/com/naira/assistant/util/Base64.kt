package com.naira.assistant.util

import kotlin.text.iterator

/**
 * Minimal RFC 4648 Base64 encoder.
 *
 * Providers want image bytes as Base64 text, and the shared module deliberately carries no
 * extra serialization or codec dependency, so the small amount of arithmetic lives here instead
 * of pulling in a library. Only encoding and size estimation are needed: the app never decodes
 * provider payloads.
 */
object Base64 {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val PADDING = '='

    /** Encodes [bytes] as padded Base64; an empty array yields an empty string. */
    fun encode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val builder = StringBuilder((bytes.size + 2) / 3 * 4)
        var index = 0
        while (index + 2 < bytes.size) {
            val first = bytes[index].toInt() and 0xFF
            val second = bytes[index + 1].toInt() and 0xFF
            val third = bytes[index + 2].toInt() and 0xFF
            builder.append(ALPHABET[first ushr 2])
            builder.append(ALPHABET[((first and 0x03) shl 4) or (second ushr 4)])
            builder.append(ALPHABET[((second and 0x0F) shl 2) or (third ushr 6)])
            builder.append(ALPHABET[third and 0x3F])
            index += 3
        }
        when (bytes.size - index) {
            1 -> {
                val first = bytes[index].toInt() and 0xFF
                builder.append(ALPHABET[first ushr 2])
                builder.append(ALPHABET[(first and 0x03) shl 4])
                builder.append(PADDING).append(PADDING)
            }
            2 -> {
                val first = bytes[index].toInt() and 0xFF
                val second = bytes[index + 1].toInt() and 0xFF
                builder.append(ALPHABET[first ushr 2])
                builder.append(ALPHABET[((first and 0x03) shl 4) or (second ushr 4)])
                builder.append(ALPHABET[(second and 0x0F) shl 2])
                builder.append(PADDING)
            }
        }
        return builder.toString()
    }

    /**
     * Number of bytes [encoded] represents, tolerating padding and line breaks so a payload copied
     * from another tool still reports a sensible size. Used for display only, never for decoding.
     */
    fun decodedSize(encoded: String): Int {
        var symbols = 0
        var padding = 0
        for (character in encoded) {
            when {
                character == PADDING -> padding++
                character.isWhitespace() -> Unit
                else -> symbols++
            }
        }
        if (symbols == 0) return 0
        val total = symbols + padding
        val groups = total / 4
        val remainder = total % 4
        val bytes = groups * 3 + remainder * 3 / 4 - padding
        return bytes.coerceAtLeast(0)
    }

    /** True when [text] looks like Base64 rather than a URL or an empty placeholder. */
    fun looksEncoded(text: String): Boolean {
        if (text.length < 4) return false
        return text.all { character ->
            character.isWhitespace() || character == PADDING ||
                    character.isLetterOrDigit() || character == '+' || character == '/'
        }
    }
}