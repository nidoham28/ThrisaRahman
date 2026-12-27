package com.naira.assistant.terminal.sandbox.manager

import com.naira.assistant.terminal.sandbox.SandboxDistribution
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Persists the distribution the user selected. */
internal class SandboxDistributionStore(
    private val file: File,
    private val temporary: File,
) {
    /** The saved selection, or Alpine on a device that never chose one. */
    fun read(): SandboxDistribution {
        if (!file.isFile) return SandboxDistribution.ALPINE
        val id = file.readText(Charsets.UTF_8).trim()
        return SandboxDistribution.entries.firstOrNull { it.id == id }
            ?: error("Unknown sandbox distribution: $id")
    }

    /** Replaces the selection atomically, so a crash can never leave it half written. */
    fun write(distribution: SandboxDistribution) {
        try {
            FileOutputStream(temporary).use { output ->
                output.write(distribution.id.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            temporary.delete()
        }
    }
}
