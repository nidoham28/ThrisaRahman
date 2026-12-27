package com.naira.assistant.sandbox.files

import android.system.Os
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEdits
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writes sandbox files atomically, guarded by an optional expected SHA-256. */
internal object SandboxFileWriter {

    /** The manager owns the mutation boundary and creates this resolver inside it. */
    suspend fun SandboxPathResolver.fileWrite(
        path: String,
        content: String,
        expectedSha256: String = "",
    ): String? = withContext(Dispatchers.IO) {
        try {
            val contentBytes = content.toByteArray(Charsets.UTF_8)
            if (contentBytes.size > ShellLimits.FILE_WRITE_MAX_BYTES) {
                return@withContext "content exceeds 1MB limit"
            }
            val file = resolvePath(path)
            if (expectedSha256.isNotBlank()) {
                if (file.exists() && !file.isFile) return@withContext "path is not a regular file"
                val current = if (file.exists()) file.readBytes() else null
                ShellFileEdits.expectedSha256Error(expectedSha256, current)?.let { return@withContext it }
            }
            writeAtomically(file, contentBytes)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            "Sandbox file write failed: ${e.message}"
        }
    }

    fun writeAtomically(
        file: File,
        content: ByteArray,
        beforeReplace: () -> String? = { null },
    ): String? {
        if (file.exists() && !file.isFile) return "path is not a regular file"
        val parent = file.parentFile ?: return "file has no parent directory"
        if (!parent.exists() && !parent.mkdirs()) return "failed to create parent directory"
        val mode = if (file.exists()) {
            Os.stat(file.absolutePath).st_mode and 0x1FF
        } else {
            0x1A4
        }
        val tempFile = File.createTempFile(".${file.name}.", ".tmp", parent)
        try {
            FileOutputStream(tempFile).use { output ->
                output.write(content)
                output.fd.sync()
            }
            Os.chmod(tempFile.absolutePath, mode)
            beforeReplace()?.let { return it }
            Os.rename(tempFile.absolutePath, file.absolutePath)
        } finally {
            tempFile.delete()
        }
        return null
    }

}
