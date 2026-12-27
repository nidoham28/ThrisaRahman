package com.naira.assistant.terminal.sandbox.process

import java.io.File
import kotlinx.serialization.Serializable

/** Identity fences recovery signals against PID reuse and a device reboot. */
@Serializable
internal data class SandboxProcessIdentity(val pid: Int, val startTicks: String, val bootId: String) {
    fun stillMatches(): Boolean = read(pid) == this

    companion object {
        fun of(process: Process): SandboxProcessIdentity? {
            val pid = runCatching { Process::class.java.getMethod("pid").invoke(process) as Long }
                .getOrNull()?.toInt() ?: runCatching {
                process.javaClass.getDeclaredField("pid").apply { isAccessible = true }.getInt(process)
            }.getOrNull() ?: return null
            return read(pid)
        }

        private fun read(pid: Int): SandboxProcessIdentity? = runCatching {
            val stat = File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')
            SandboxProcessIdentity(pid, stat[19], File("/proc/sys/kernel/random/boot_id").readText().trim())
        }.getOrNull()
    }
}
