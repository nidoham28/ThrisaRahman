package com.naira.assistant.terminal.sandbox.manager

import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.files.SandboxPathResolver
import java.io.File

/** Checks and repairs the two guest files every command needs: `/bin/sh` and the dynamic linker. */
internal class SandboxBinaries(private val layout: SandboxLayout) {

    fun shellExists(distribution: SandboxDistribution, resolver: SandboxPathResolver): Boolean =
        runCatching { resolver.resolvePath("/bin/sh").isFile }.getOrDefault(false)

    fun linkerExists(distribution: SandboxDistribution, resolver: SandboxPathResolver): Boolean {
        val paths = if (distribution.usesApt) {
            listOf("/lib/ld-linux-aarch64.so.1", "/lib/aarch64-linux-gnu/ld-linux-aarch64.so.1",
                "/usr/lib/aarch64-linux-gnu/ld-linux-aarch64.so.1")
        } else listOf("/lib/ld-musl-aarch64.so.1", "/usr/lib/ld-musl-aarch64.so.1")
        return paths.any { runCatching { resolver.resolvePath(it).isFile }.getOrDefault(false) }
    }

    /** An Alpine rootfs without a usable `/bin/sh` gets a copy of busybox in its place. */
    fun ensureShell(distribution: SandboxDistribution, resolver: SandboxPathResolver): Boolean {
        if (shellExists(distribution, resolver)) return true
        if (distribution != SandboxDistribution.ALPINE) return false
        return try {
            val busybox = resolver.resolvePath("/bin/busybox")
            if (!busybox.isFile) return false
            val sh = File(layout.rootfs(distribution), "bin/sh")
            sh.delete()
            busybox.copyTo(sh)
            sh.setExecutable(true)
            true
        } catch (_: Exception) { false }
    }
}
