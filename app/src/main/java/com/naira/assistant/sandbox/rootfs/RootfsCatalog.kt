package com.naira.assistant.sandbox.rootfs

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror
import java.net.URL

/** Where each pinned rootfs archive comes from and the SHA-256 it must match. */
internal object RootfsCatalog {
    private const val DEBIAN_ROOTFS_PATH =
        "debuerreotype/docker-debian-artifacts/5994ab615f09f401eef80676e152b497e2a7b3ba/trixie/oci/blobs/rootfs.tar.gz"

    fun archiveUrl(distribution: SandboxDistribution, mirror: SandboxMirror = SandboxMirror.OFFICIAL): String =
        archiveUrls(distribution, mirror).first()

    /** Each source of the mirror in try order; the official archive is always the last resort. */
    fun archiveUrls(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
    ): List<String> {
        val official = officialArchiveUrl(distribution)
        val host = mirror.host ?: return listOf(official)
        val path = URL(official).path
        return when (distribution) {
            SandboxDistribution.ALPINE -> listOf("https://$host$path", official)
            SandboxDistribution.UBUNTU -> listOf("https://$host/ubuntu-cdimage$path", official)
            // Package mirrors do not host the pinned Debian OCI blob. Keep its existing proxies.
            SandboxDistribution.DEBIAN -> listOf(
                "https://ghfast.top/$official",
                "https://ghproxy.net/$official",
                official,
            )
        }
    }

    private fun officialArchiveUrl(distribution: SandboxDistribution): String = when (distribution) {
        SandboxDistribution.ALPINE -> "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-minirootfs-3.21.0-aarch64.tar.gz"
        // Official Debian container rootfs; commit and OCI layer digest pin the arm64 image.
        SandboxDistribution.DEBIAN -> "https://raw.githubusercontent.com/$DEBIAN_ROOTFS_PATH"
        SandboxDistribution.UBUNTU -> "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"
    }

    fun archiveSha256(distribution: SandboxDistribution): String = when (distribution) {
        SandboxDistribution.ALPINE -> "f31202c4070c4ef7de9e157e1bd01cb4da3a2150035d74ea5372c5e86f1efac1"
        // trixie/oci/blobs/image-manifest.json at the same fixed commit.
        SandboxDistribution.DEBIAN -> "db6281b9e7f663fba4d694153c7a8fb2db45a64e85f34ab224626044fb4cabcb"
        // Canonical's releases/24.04/release/SHA256SUMS.
        SandboxDistribution.UBUNTU -> "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2"
    }

    fun archiveBytes(distribution: SandboxDistribution): Long = when (distribution) {
        SandboxDistribution.ALPINE -> 3_851_686L
        SandboxDistribution.DEBIAN -> 49_778_695L
        SandboxDistribution.UBUNTU -> 29_936_675L
    }
}
