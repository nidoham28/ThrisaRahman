package com.naira.assistant.terminal.sandbox.manager

import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.files.SandboxPathResolver
import com.naira.assistant.terminal.sandbox.packages.AlpinePackageMetadataStore
import com.naira.assistant.terminal.sandbox.packages.AptPackageBase
import com.naira.assistant.terminal.sandbox.rootfs.AndroidSystemCertificates
import com.naira.assistant.terminal.sandbox.rootfs.RootfsConfigurator
import java.io.File

/** Brings a rootfs installed by an older Naira up to date before it admits a command. */
internal object RootfsRepairs {

    /** Small repair writes; the caller holds the rootfs mutation lock. */
    fun apply(distribution: SandboxDistribution, rootfs: File, resolver: SandboxPathResolver) {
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
    }
}
