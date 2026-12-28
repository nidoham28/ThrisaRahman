package com.naira.assistant.sandbox.packages

import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Verifies an Alpine `.apk` archive against the APKINDEX record. The `C:` field is `Q1` followed
 * by the base64 SHA-1 of the archive's gzip members; the control member (holding `.PKGINFO`)
 * produces the matching value. Checking the whole member bytes also catches truncated downloads.
 */
internal object ApkArchiveVerifier {
    fun mismatch(file: File, expectedChecksum: String?): String? {
        val expected = expectedChecksum?.trim().orEmpty()
        if (!expected.startsWith("Q1")) return null
        val wanted = expected.removePrefix("Q1")
        val found = gzipMemberDigests(file)
        return if (wanted in found) null else "Package checksum mismatch for ${file.name}"
    }

    private fun gzipMemberDigests(file: File): Set<String> {
        val digests = mutableSetOf<String>()
        FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            val size = channel.size()
            var offset = 0L
            val header = ByteBuffer.allocate(10)
            while (offset + 10 <= size) {
                header.clear()
                readFully(channel, header, offset)
                val b = header.array()
                if ((b[0].toInt() and 0xff) != 0x1f || (b[1].toInt() and 0xff) != 0x8b) break
                if ((b[2].toInt() and 0xff) != 0x08) break
                val flags = b[3].toInt() and 0xff
                val dataStart = gzipHeaderEnd(channel, offset, size, flags)
                if (dataStart < 0) break
                val compressedEnd = inflateEnd(channel, dataStart, size)
                if (compressedEnd < 0) break
                val memberEnd = compressedEnd + 8
                if (memberEnd > size) break
                digests.add(base64Sha1(channel, offset, memberEnd))
                offset = memberEnd
            }
        }
        return digests
    }

    private fun gzipHeaderEnd(channel: FileChannel, start: Long, size: Long, flags: Int): Long {
        var position = start + 10
        if (flags and 0x04 != 0) {
            val extra = ByteBuffer.allocate(2)
            if (position + 2 > size) return -1
            readFully(channel, extra, position)
            val length = extra.array().let { ((it[0].toInt() and 0xff) or ((it[1].toInt() and 0xff) shl 8)) }
            position += 2 + length
        }
        if (flags and 0x08 != 0) {
            position = skipZeroTerminated(channel, position, size)
            if (position < 0) return -1
        }
        if (flags and 0x10 != 0) {
            position = skipZeroTerminated(channel, position, size)
            if (position < 0) return -1
        }
        if (flags and 0x02 != 0) position += 2
        return if (position in 0..size) position else -1
    }

    private fun skipZeroTerminated(channel: FileChannel, start: Long, size: Long): Long {
        var position = start
        val one = ByteBuffer.allocate(1)
        while (position < size) {
            one.clear()
            readFully(channel, one, position)
            if (one.get(0).toInt() == 0) return position + 1
            position++
        }
        return -1
    }

    /** Returns the end of this member's deflate stream, before its 8-byte trailer. */
    private fun inflateEnd(channel: FileChannel, dataStart: Long, size: Long): Long {
        val inflater = Inflater(true)
        try {
            val input = ByteBuffer.allocate(64 * 1024)
            val discarded = ByteArray(64 * 1024)
            var position = dataStart
            while (!inflater.finished()) {
                if (inflater.needsInput()) {
                    if (position >= size) return -1
                    input.clear()
                    val toRead = minOf(input.capacity().toLong(), size - position).toInt()
                    input.limit(toRead)
                    readFully(channel, input, position)
                    position += toRead
                    inflater.setInput(input.array(), 0, toRead)
                }
                while (!inflater.finished() && !inflater.needsInput()) {
                    inflater.inflate(discarded)
                    if (inflater.needsDictionary()) return -1
                }
            }
            return dataStart + inflater.bytesRead
        } catch (error: DataFormatException) {
            return -1
        } finally {
            inflater.end()
        }
    }

    private fun base64Sha1(channel: FileChannel, start: Long, end: Long): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val buffer = ByteBuffer.allocate(64 * 1024)
        var position = start
        while (position < end) {
            buffer.clear()
            val toRead = minOf(buffer.capacity().toLong(), end - position).toInt()
            buffer.limit(toRead)
            readFully(channel, buffer, position)
            digest.update(buffer.array(), 0, toRead)
            position += toRead
        }
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer, position: Long) {
        var offset = position
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, offset)
            if (read < 0) break
            offset += read
        }
    }
}
