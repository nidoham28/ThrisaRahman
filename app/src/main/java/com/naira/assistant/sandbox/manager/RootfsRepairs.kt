package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.files.SandboxPathResolver
import com.naira.assistant.sandbox.packages.AlpinePackageMetadataStore
import com.naira.assistant.sandbox.packages.AptPackageBase
import com.naira.assistant.sandbox.rootfs.AndroidSystemCertificates
import com.naira.assistant.sandbox.rootfs.RootfsConfigurator
import java.io.File

/** Brings a rootfs installed by an older Naira up to date before it admits a command. */
internal object RootfsRepairs {

    // Bump when a repair below changes, so already-repaired rootfs run the new repair once.
    private const val MARKER_VERSION = 1
    private const val MARKER_PATH = "etc/naira/rootfs-repaired"

    /**
     * Repairs a legacy rootfs once and stores a marker, so ordinary commands do not re-scan
     * /etc/passwd and package metadata on every invocation. The caller holds the mutation lock.
     */
    fun apply(distribution: SandboxDistribution, rootfs: File, resolver: SandboxPathResolver) {
        val marker = File(rootfs, MARKER_PATH)
        val recorded = marker.takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()
        if (recorded == MARKER_VERSION) {
            resolver.ensureSandboxMountTargets()
            return
        }
        resolver.ensureSandboxMountTargets()
        // A rootfs installed before the guest repositories moved to plain HTTP keeps failing TLS
        // verification, so apt never fetches an index and every install says "unable to locate".
        RootfsConfigurator.usePlainHttp(rootfs)
        if (distribution.usesApt) {
            // A rootfs installed before certificates were seeded would keep failing apt TLS checks.
            AndroidSystemCertificates.installIfMissing(rootfs)
            AptPackageBase.prepare(rootfs)
        } else AlpinePackageMetadataStore(rootfs).ensurePackageMetadata()
        // Older images logged root into /root; the shared home is mounted at /home/naira.
        val passwd = resolver.resolvePath("/etc/passwd")
        if (passwd.isFile) {
            val content = passwd.readText()
            val updated = content.replace(Regex("^(root:[^:]*:0:0:[^:]*:)/root(:)", RegexOption.MULTILINE),
                "$1/home/naira$2")
            if (updated != content) passwd.writeText(updated)
        }
        try {
            marker.parentFile?.mkdirs()
            marker.writeText(MARKER_VERSION.toString())
        } catch (_: Exception) {
            // The next command will simply run the repairs again.
        }
    }
}