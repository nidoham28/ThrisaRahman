package com.naira.assistant.terminal.sandbox.packages

import com.naira.assistant.terminal.sandbox.SandboxManager
import java.io.File

/** Reads `lib/apk/db/installed`, the authoritative record of what the guest's apk installed. */
internal object AlpineInstalledDb {
    fun read(rootfsDir: File): List<SandboxManager.PackageInfo> {
        val db = File(rootfsDir, "lib/apk/db/installed")
        val packages = mutableListOf<SandboxManager.PackageInfo>()
        var name = ""
        var version = ""
        var description = ""
        fun flush() {
            if (name.isNotBlank()) packages.add(SandboxManager.PackageInfo(name, version, description = description))
            name = ""
            version = ""
            description = ""
        }
        if (db.isFile) db.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                when {
                    line.startsWith("P:") -> name = line.substring(2).trim()
                    line.startsWith("V:") -> version = line.substring(2).trim()
                    line.startsWith("T:") -> description = line.substring(2).trim()
                    line.isBlank() -> flush()
                }
            }
        }
        flush()
        return packages
    }
}
