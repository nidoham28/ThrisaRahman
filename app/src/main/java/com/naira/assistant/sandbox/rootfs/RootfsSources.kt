package com.naira.assistant.sandbox.rootfs

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror

/** The package sources written into a rootfs, and the index URL that probes a mirror. */
internal object RootfsSources {
    private val plainHttpHosts = listOf(
        "deb.debian.org",
        "security.debian.org",
        "ports.ubuntu.com",
        "dl-cdn.alpinelinux.org",
    ) + SandboxMirror.entries.mapNotNull { it.host }

    /** `main` alone hides every `community` package, including pip, npm and most language tooling. */
    fun alpineRepositories(mirror: SandboxMirror): String =
        mirror.alpineRepositories.joinToString("\n", postfix = "\n")

    fun aptSources(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
    ): String = when (distribution) {
        SandboxDistribution.DEBIAN -> buildString {
            val base = debianBase(mirror)
            appendLine("deb $base trixie main")
            appendLine("deb $base trixie-updates main")
            appendLine("deb ${debianSecurityBase(mirror)} trixie-security main")
        }
        SandboxDistribution.UBUNTU -> buildString {
            val base = ubuntuPortsBase(mirror)
            val suites = listOf("noble", "noble-updates", "noble-security")
            suites.forEach { appendLine("deb $base $it main restricted universe multiverse") }
        }
        SandboxDistribution.ALPINE -> error("Alpine uses APK repositories")
    }

    /** Host-side probe URL uses HTTPS so it is allowed under Android's cleartext-traffic policy. */
    fun packageIndexUrl(distribution: SandboxDistribution, mirror: SandboxMirror): String =
        when (distribution) {
            SandboxDistribution.ALPINE -> "https://${mirror.host ?: "dl-cdn.alpinelinux.org"}/alpine/v3.21/main/aarch64/APKINDEX.tar.gz"
            SandboxDistribution.DEBIAN -> "https://${mirror.host ?: "deb.debian.org"}/debian/dists/trixie/Release"
            SandboxDistribution.UBUNTU -> "https://${mirror.host ?: "ports.ubuntu.com"}/ubuntu-ports/dists/noble/Release"
        }

    /**
     * Turns the known repository hosts in [text] from HTTPS into plain HTTP. Package authenticity
     * comes from apt/apk GPG signatures, while TLS inside the guest depends on the device network
     * path and kept failing verification.
     */
    fun toPlainHttp(text: String): String =
        plainHttpHosts.fold(text) { acc, host -> acc.replace("https://$host", "http://$host") }

    // Plain HTTP for the guest repositories, for the reason given on [toPlainHttp].
    private fun debianBase(mirror: SandboxMirror) = "http://${mirror.host ?: "deb.debian.org"}/debian"

    private fun debianSecurityBase(mirror: SandboxMirror) =
        "http://${mirror.host ?: "security.debian.org"}/debian-security"

    private fun ubuntuPortsBase(mirror: SandboxMirror) = "http://${mirror.host ?: "ports.ubuntu.com"}/ubuntu-ports"
}
