package com.naira.assistant.terminal.sandbox.packages

import com.naira.assistant.terminal.sandbox.files.SandboxPathResolver
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Records the base package set of a fresh apt rootfs and keeps package hooks from starting daemons. */
internal object AptPackageBase {

    /** Called on staging before publication and before any legacy rootfs admits a shell command. */
    fun prepare(rootfsDir: File) {
        if (!rootfsDir.isDirectory) return
        val paths = SandboxPathResolver(rootfsDir, rootfsDir, "", "") { null }
        if (!paths.resolvePath("/var/lib/dpkg/status").isFile) return
        val baseFile = paths.resolvePath("/etc/naira/apt-base-packages")
        if (!baseFile.exists()) {
            val installed = DpkgStatus.readInstalled(rootfsDir, includeUnconfigured = true)
            check(baseFile.parentFile?.let { it.isDirectory || it.mkdirs() } == true) {
                "Cannot create APT base metadata directory"
            }
            baseFile.writeText(installed.joinToString("\n", postfix = "\n") { it.info.name })
        }
        // Resolve the parent in the guest, and preserve any user-provided policy entry.
        val policyParent = paths.resolvePath("/usr/sbin")
        val policy = File(policyParent, "policy-rc.d")
        if (!Files.exists(policy.toPath(), NOFOLLOW_LINKS)) {
            check(policyParent.isDirectory || policyParent.mkdirs()) { "Cannot create /usr/sbin" }
            policy.writeText("#!/bin/sh\nexit 101\n")
            check(policy.setExecutable(true)) { "Cannot make policy-rc.d executable" }
        }
    }
}
