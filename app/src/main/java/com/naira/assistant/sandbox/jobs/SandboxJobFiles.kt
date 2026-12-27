package com.naira.assistant.sandbox.jobs

import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.encodeToString

/** On-disk form of a job: its metadata JSON and the inactive half of its two output slots. */
internal class SandboxJobFiles(private val directory: File) {

    /**
     * Writes the output and metadata of [entry]. Metadata is written last and atomically, so it
     * is the single point that publishes both the new output bytes and the counters that match.
     */
    fun persist(entry: SandboxJobEntry) {
        try {
            val output = entry.output
            val published = if (output == null) entry.record else {
                // Write only the inactive slot. Metadata atomically publishes its bytes and counters.
                val next = entry.record.copy(
                    outputSlot = 1 - entry.record.outputSlot,
                    outputBytes = output.totalBytes,
                    truncated = output.truncated,
                )
                writeAtomically(outputFile(next), output.text().toByteArray(Charsets.UTF_8))
                next
            }
            writeAtomically(
                File(directory, "${published.jobId}.json"),
                SandboxJobJson.encodeToString(published).toByteArray(Charsets.UTF_8),
            )
            entry.record = published
            entry.persistenceFailure = null
            entry.checkpointNanos = System.nanoTime()
        } catch (error: Exception) {
            entry.persistenceFailure = "Cannot persist sandbox job: ${error.message ?: error.javaClass.simpleName}"
            throw error
        }
    }

    /** The job's output text, read back from the slot its record names when it is not in memory. */
    fun retainedOutput(entry: SandboxJobEntry): String = entry.output?.text() ?: run {
        val file = outputFile(entry.record)
        check(file.isFile && file.length() <= ShellLimits.COMMAND_OUTPUT_MAX_BYTES) { "Missing or oversized sandbox job output" }
        file.readText(Charsets.UTF_8)
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        val temporary = File(directory, "${target.name}.tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
    }

    private fun outputFile(record: SandboxJobRecord): File {
        check(record.outputSlot in 0..1) { "Invalid sandbox output slot" }
        val suffix = if (record.outputSlot == 0) ".output" else ".output-next"
        return File(directory, "${record.jobId}$suffix")
    }
}
