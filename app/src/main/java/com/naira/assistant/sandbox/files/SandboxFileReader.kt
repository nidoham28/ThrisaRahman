package com.naira.assistant.sandbox.files

import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEdits
import com.naira.assistant.presentation.terminal.tool.result.output.ShellTextLines
import com.naira.assistant.presentation.terminal.tool.result.output.ShellUtf8
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bounded, hash-reporting reads of sandbox files through the path resolver. */
internal object SandboxFileReader {

    suspend fun SandboxPathResolver.fileRead(
        path: String,
        offset: Long,
        limit: Long,
    ): ShellFileReadResult = withContext(Dispatchers.IO) {
        val file = resolvePath(path)
        if (!file.exists()) throw IllegalStateException("File not found: $path")
        val totalBytes = file.length()
        val normalizedOffset = offset.coerceAtLeast(0)
        val start = normalizedOffset.coerceAtMost(totalBytes)
        val effectiveLimit = if (limit in 1..ShellLimits.FILE_READ_MAX_BYTES) {
            limit
        } else {
            ShellLimits.FILE_READ_MAX_BYTES
        }
        val requestedBytes = minOf(effectiveLimit, totalBytes - start).toInt()
        val buffer = ByteArray(requestedBytes)
        val bytesRead = java.io.RandomAccessFile(file, "r").use { input ->
            input.seek(start)
            var totalRead = 0
            while (totalRead < buffer.size) {
                val count = input.read(buffer, totalRead, buffer.size - totalRead)
                if (count <= 0) break
                totalRead += count
            }
            totalRead
        }
        val (content, consumed) = ShellUtf8.decodeFileSlice(
            buffer,
            bytesRead,
            reachesEndOfFile = start + bytesRead >= totalBytes,
        )
        val completeBytes = if (totalBytes <= ShellLimits.FILE_READ_MAX_BYTES) file.readBytes() else null
        ShellFileReadResult(
            bytesRead = consumed.toLong(),
            content = content,
            lines = ShellTextLines.count(content),
            totalLines = completeBytes?.let { ShellTextLines.count(String(it, Charsets.UTF_8)) } ?: 0,
            // Whole-file hash for expected_sha256, bounded like Conch's 16 MB editable size.
            sha256 = completeBytes?.let(ShellFileEdits::sha256)
                ?: if (totalBytes <= SANDBOX_HASHABLE_FILE_BYTES) streamingFileSha256(file) else "",
            totalBytes = totalBytes,
            returnedBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
            offset = start,
            limit = effectiveLimit,
            truncated = start + bytesRead < totalBytes,
        )
    }

    /** Files up to this size get a whole-file sha256 on read; matches Conch's maxEditableFileSize. */
    const val SANDBOX_HASHABLE_FILE_BYTES = 16L shl 20

    fun streamingFileSha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

}
