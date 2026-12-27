package com.naira.assistant.terminal.sandbox.rootfs

import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.SandboxMirror
import com.naira.assistant.terminal.sandbox.packages.AlpinePackageMetadataStore
import com.naira.assistant.terminal.sandbox.packages.AptPackageBase
import java.io.File
import java.nio.file.Files

/** Brings a rootfs to the directory layout and package sources the terminal expects. */
internal object RootfsConfigurator {

    fun configure(
        distribution: SandboxDistribution,
        rootfs: File,
        mirror: SandboxMirror = SandboxMirror.OFFICIAL,
    ) {
        val files = RootfsFiles(rootfs)
        listOf("tmp", "run", "dev", "proc", "sys", "home/naira", "mnt/shared", "var/lock").forEach {
            files.directory(it)
        }
        files.directory("tmp").apply {
            setReadable(true, false)
            setWritable(true, false)
            setExecutable(true, false)
        }
        files.write("etc/resolv.conf", "nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        val passwd = files.configurationFile("etc/passwd")
        check(passwd.isFile) { "Rootfs is missing /etc/passwd" }
        val updatedPasswd = passwd.readText().lineSequence().joinToString("\n") { line ->
            val fields = line.split(':').toMutableList()
            if (fields.size >= 7 && fields[0] == "root" && fields[2] == "0") {
                fields[5] = "/home/naira"
                fields.joinToString(":")
            } else {
                line
            }
        }
        files.write("etc/passwd", updatedPasswd)
        if (distribution.usesApt) {
            configureApt(files, distribution, mirror)
        } else {
            listOf("var/cache/apk", "etc/apk/cache").forEach { files.directory(it) }
            files.write("etc/apk/repositories", RootfsSources.alpineRepositories(mirror))
            AlpinePackageMetadataStore(rootfs).apply {
                captureBaseWorld(force = true)
                writeExplicitPackages(emptySet())
            }
        }
    }

    /** Rewrites only the package sources of an installed rootfs after a mirror change. */
    fun configureSources(
        distribution: SandboxDistribution,
        rootfs: File,
        mirror: SandboxMirror,
    ) {
        if (!rootfs.isDirectory) return
        val files = RootfsFiles(rootfs)
        if (distribution.usesApt) {
            configureAptSources(files, distribution, mirror)
        } else {
            files.write("etc/apk/repositories", RootfsSources.alpineRepositories(mirror))
            files.directory("var/cache/apk")
            files.directory("etc/apk/cache")
        }
    }

    /**
     * Repairs a rootfs installed while the guest repositories still used HTTPS: TLS verification
     * inside the guest kept failing, so apt never fetched an index and no package could install.
     * Rewriting the known hosts keeps apt/apk GPG signature checks intact.
     */
    fun usePlainHttp(rootfs: File) {
        listOf("etc/apt/sources.list", "etc/apk/repositories").forEach { relative ->
            val file = File(rootfs, relative)
            if (!file.isFile) return@forEach
            val text = runCatching { file.readText() }.getOrNull() ?: return@forEach
            val rewritten = RootfsSources.toPlainHttp(text)
            if (rewritten != text) runCatching { file.writeText(rewritten) }
        }
    }

    private fun configureApt(files: RootfsFiles, distribution: SandboxDistribution, mirror: SandboxMirror) {
        val rootfs = files.rootfs
        listOf("var/lib/apt/lists/partial", "var/cache/apt/archives/partial", "var/lib/dpkg/updates").forEach {
            files.directory(it)
        }
        // PRoot cannot perform real setuid sandboxing. Retain apt's signed repository verification.
        files.write("etc/apt/apt.conf.d/99naira", """
            APT::Sandbox::User "root";
            Dpkg::Use-Pty "0";
            Dpkg::Options {
                "--force-confdef";
                "--force-confold";
            };
        """.trimIndent() + "\n")
        // Standard Debian/Ubuntu package helpers consult this before trying to start daemons.
        files.write("usr/sbin/policy-rc.d", "#!/bin/sh\nexit 101\n", executable = true)
        // Login shells receive the same noninteractive defaults used by the manager's apt commands.
        files.write("etc/profile.d/naira-sandbox.sh", """
            export DEBIAN_FRONTEND=noninteractive
            export DEBCONF_NONINTERACTIVE_SEEN=true
            export container=proot
        """.trimIndent() + "\n")
        configureAptSources(files, distribution, mirror)
        // Base images ship no trust anchors and PRoot cannot run update-ca-certificates, so apt
        // would fail TLS verification before downloading anything.
        AndroidSystemCertificates.installIfMissing(rootfs)
        // Capture the initial package set before staging can admit user commands.
        AptPackageBase.prepare(rootfs)
    }

    /**
     * Replaces the image's deb822 or distro-provided sources with one explicit list. Ubuntu's
     * arm64 archive lives on ubuntu-ports and its desktop packages need universe, so both are
     * written instead of relying on whatever the base image happened to enable.
     */
    private fun configureAptSources(files: RootfsFiles, distribution: SandboxDistribution, mirror: SandboxMirror) {
        val sourcesDir = files.directory("etc/apt/sources.list.d")
        sourcesDir.listFiles()?.forEach { stale ->
            if (Files.isSymbolicLink(stale.toPath())) check(stale.delete()) { "Cannot remove stale apt source" }
            else check(stale.deleteRecursively()) { "Cannot remove stale apt source" }
        }
        files.write("etc/apt/sources.list", RootfsSources.aptSources(distribution, mirror))
        // Lists fetched from the previous sources must not shadow the new ones.
        val lists = files.directory("var/lib/apt/lists")
        lists.listFiles()?.forEach { cached ->
            if (cached.name == "partial" || cached.name == "lock") return@forEach
            if (Files.isSymbolicLink(cached.toPath())) cached.delete()
            else cached.deleteRecursively()
        }
    }
}
