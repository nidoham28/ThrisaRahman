package com.naira.assistant.terminal.sandbox.packages

import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.files.SandboxPathResolver
import java.io.File

/** Reads the dpkg status database of a Debian or Ubuntu rootfs. */
internal object DpkgStatus {

    /** One present package; [essential] also covers packages dpkg marks as protected. */
    data class Installed(val info: SandboxManager.PackageInfo, val essential: Boolean)

    /**
     * Lists the packages dpkg reports as present. With [includeUnconfigured], unpacked and
     * half-configured packages count too, so a failed transaction still shows what it changed.
     */
    fun readInstalled(rootfsDir: File, includeUnconfigured: Boolean = false): List<Installed> {
        val paths = SandboxPathResolver(rootfsDir, rootfsDir, "", "") { null }
        val statusFile = paths.resolvePath("/var/lib/dpkg/status")
        check(statusFile.isFile) { "dpkg status database not found" }
        val installed = mutableListOf<Installed>()
        val fields = linkedMapOf<String, String>()
        var previousField: String? = null
        val presentStates = if (includeUnconfigured) {
            setOf("installed", "unpacked", "half-configured", "half-installed", "triggers-awaited", "triggers-pending")
        } else setOf("installed")
        fun flush() {
            val status = fields["Status"].orEmpty().trim().split(Regex("\\s+"))
            val name = fields["Package"].orEmpty()
            val version = fields["Version"].orEmpty()
            val validErrorState = status.getOrNull(1) == "ok" ||
                (includeUnconfigured && status.getOrNull(1) == "reinstreq")
            if (status.size == 3 && validErrorState && status[2] in presentStates &&
                name.isNotBlank() && version.isNotBlank()) {
                val architecture = fields["Architecture"].orEmpty()
                val displayName = if (architecture.isNotBlank() && architecture !in setOf("arm64", "all")) {
                    "$name:$architecture"
                } else name
                val sizeKiB = fields["Installed-Size"]?.trim()?.toLongOrNull()?.coerceAtLeast(0) ?: 0
                val description = fields["Description"].orEmpty().lineSequence()
                    .map { if (it == ".") "" else it }.joinToString("\n")
                installed.add(Installed(
                    SandboxManager.PackageInfo(displayName, version, sizeKiB.coerceAtMost(Long.MAX_VALUE / 1024) * 1024, description),
                    fields["Essential"].equals("yes", true) || fields["Protected"].equals("yes", true),
                ))
            }
            fields.clear()
            previousField = null
        }
        statusFile.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                when {
                    line.isBlank() -> flush()
                    line.startsWith(' ') || line.startsWith('\t') -> previousField?.let { key ->
                        fields[key] = fields[key].orEmpty() + "\n" + line.substring(1)
                    }
                    ':' in line -> {
                        val key = line.substringBefore(':')
                        fields[key] = line.substringAfter(':').trimStart()
                        previousField = key
                    }
                    else -> previousField = null
                }
            }
        }
        flush()
        return installed
    }
}
