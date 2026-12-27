package com.naira.assistant.sandbox.files

import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.edit.ShellFileEdits
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Applies file_edit batches to a sandbox file and writes the result back atomically. */
internal object SandboxFileEditor {

    /** The manager owns the mutation boundary and creates this resolver inside it. */
    suspend fun SandboxPathResolver.fileEdit(
        path: String,
        edits: List<ShellFileEdit>,
        expectedSha256: String = "",
    ): ShellFileEditResult = withContext(Dispatchers.IO) {
        try {
            val file = resolvePath(path)
            if (!file.exists()) {
                return@withContext ShellFileEditResult(0, error = "File not found: $path")
            }
            if (!file.isFile) {
                return@withContext ShellFileEditResult(0, error = "path is not a regular file")
            }
            if (file.length() > ShellLimits.FILE_EDIT_MAX_BYTES) {
                return@withContext ShellFileEditResult(0, error = "file exceeds 16MB edit limit")
            }

            val originalBytes = file.readBytes()
            if (originalBytes.size > ShellLimits.FILE_EDIT_MAX_BYTES) {
                return@withContext ShellFileEditResult(0, error = "file exceeds 16MB edit limit")
            }
            ShellFileEdits.expectedSha256Error(expectedSha256, originalBytes)?.let {
                return@withContext ShellFileEditResult(0, error = it)
            }
            val (editedContent, editResult) = ShellFileEdits.apply(
                content = originalBytes.toString(Charsets.UTF_8),
                edits = edits,
            )
            if (editedContent == null) return@withContext editResult

            val editedBytes = editedContent.toByteArray(Charsets.UTF_8)
            if (editedBytes.size > ShellLimits.FILE_EDIT_MAX_BYTES) {
                return@withContext ShellFileEditResult(0, error = "edited file exceeds 16MB limit")
            }
            val writeError = SandboxFileWriter.writeAtomically(file, editedBytes) {
                if (!file.readBytes().contentEquals(originalBytes)) {
                    "file changed concurrently before edit could be applied"
                } else {
                    null
                }
            }
            if (writeError != null) {
                return@withContext ShellFileEditResult(0, error = writeError)
            }
            editResult.copy(sha256 = ShellFileEdits.sha256(editedBytes))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            ShellFileEditResult(0, error = "Sandbox file edit failed: ${e.message}")
        }
    }

}
