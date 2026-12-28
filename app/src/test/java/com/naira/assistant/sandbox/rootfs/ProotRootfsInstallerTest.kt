package com.naira.assistant.sandbox.rootfs

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pins what the installer writes into a rootfs: where each archive comes from, and the files an
 * Alpine or Debian guest needs before its package manager can fetch anything.
 */
class ProotRootfsInstallerTest {

    private lateinit var rootfs: File

    @Before
    fun createRootfs() {
        rootfs = Files.createTempDirectory("naira-rootfs").toFile()
        File(rootfs, "etc").mkdirs()
        File(rootfs, "etc/passwd").writeText(
            "root:x:0:0:root:/root:/bin/sh\nnaira:x:1000:1000::/home/naira:/bin/sh\n",
        )
    }

    @After
    fun deleteRootfs() {
        rootfs.deleteRecursively()
    }

    @Test
    fun `each distribution has one pinned official archive and checksum`() {
        val alpine = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-minirootfs-3.21.0-aarch64.tar.gz"
        assertEquals(alpine, RootfsCatalog.archiveUrl(SandboxDistribution.ALPINE))
        assertEquals(
            "f31202c4070c4ef7de9e157e1bd01cb4da3a2150035d74ea5372c5e86f1efac1",
            RootfsCatalog.archiveSha256(SandboxDistribution.ALPINE),
        )
        assertEquals(3_851_686L, RootfsCatalog.archiveBytes(SandboxDistribution.ALPINE))

        val ubuntu = RootfsCatalog.archiveUrl(SandboxDistribution.UBUNTU)
        assertTrue(ubuntu, ubuntu.startsWith("https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"))
        assertEquals(
            "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2",
            RootfsCatalog.archiveSha256(SandboxDistribution.UBUNTU),
        )
        assertEquals(29_936_675L, RootfsCatalog.archiveBytes(SandboxDistribution.UBUNTU))

        assertTrue(RootfsCatalog.archiveUrl(SandboxDistribution.DEBIAN).startsWith("https://raw.githubusercontent.com/"))
    }

    @Test
    fun `a mirror is tried before the official source for alpine`() {
        val urls = RootfsCatalog.archiveUrls(SandboxDistribution.ALPINE, SandboxMirror.ALIYUN)

        assertEquals("https://mirrors.aliyun.com/alpine/v3.21/releases/aarch64/alpine-minirootfs-3.21.0-aarch64.tar.gz", urls[0])
        assertEquals(RootfsCatalog.archiveUrl(SandboxDistribution.ALPINE), urls[1])
    }

    @Test
    fun `debian keeps its proxies because package mirrors do not host its archive`() {
        val urls = RootfsCatalog.archiveUrls(SandboxDistribution.DEBIAN, SandboxMirror.ALIYUN)

        assertEquals(3, urls.size)
        assertTrue(urls[0], urls[0].startsWith("https://ghfast.top/"))
        assertTrue(urls[1], urls[1].startsWith("https://ghproxy.net/"))
        assertEquals(RootfsCatalog.archiveUrl(SandboxDistribution.DEBIAN), urls[2])
    }

    @Test
    fun `the official mirror has a single source`() {
        assertEquals(
            listOf(RootfsCatalog.archiveUrl(SandboxDistribution.UBUNTU)),
            RootfsCatalog.archiveUrls(SandboxDistribution.UBUNTU, SandboxMirror.OFFICIAL),
        )
    }

    @Test
    fun `an alpine rootfs gets its home, name servers and both apk repositories`() {
        RootfsConfigurator.configure(SandboxDistribution.ALPINE, rootfs, SandboxMirror.TUNA)

        assertEquals(
            listOf("root:x:0:0:root:/home/naira:/bin/sh", "naira:x:1000:1000::/home/naira:/bin/sh"),
            File(rootfs, "etc/passwd").readLines(),
        )
        assertEquals("nameserver 8.8.8.8\nnameserver 1.1.1.1\n", File(rootfs, "etc/resolv.conf").readText())
        assertEquals(
            "http://mirrors.tuna.tsinghua.edu.cn/alpine/v3.21/main\n" +
                "http://mirrors.tuna.tsinghua.edu.cn/alpine/v3.21/community\n",
            File(rootfs, "etc/apk/repositories").readText(),
        )
        listOf("tmp", "run", "dev", "proc", "sys", "home/naira", "mnt/shared", "var/lock", "var/cache/apk", "etc/apk/cache")
            .forEach { assertTrue("/$it", File(rootfs, it).isDirectory) }
        // Package bookkeeping starts empty so the first user install is recorded as explicit.
        assertTrue(File(rootfs, "etc/naira/base-world").isFile)
        assertEquals("", File(rootfs, "etc/naira/explicit-packages").readText())
    }

    @Test
    fun `a debian rootfs gets apt sources, noninteractive defaults and a service guard`() {
        RootfsConfigurator.configure(SandboxDistribution.DEBIAN, rootfs, SandboxMirror.OFFICIAL)

        assertEquals(
            listOf(
                "deb http://deb.debian.org/debian trixie main",
                "deb http://deb.debian.org/debian trixie-updates main",
                "deb http://security.debian.org/debian-security trixie-security main",
            ),
            File(rootfs, "etc/apt/sources.list").readLines(),
        )
        assertEquals("#!/bin/sh\nexit 101\n", File(rootfs, "usr/sbin/policy-rc.d").readText())
        assertTrue(File(rootfs, "etc/profile.d/naira-sandbox.sh").readText().contains("export DEBIAN_FRONTEND=noninteractive"))
        assertTrue(File(rootfs, "etc/apt/apt.conf.d/99naira").readText().contains("APT::Sandbox::User \"root\";"))
        listOf("var/lib/apt/lists/partial", "var/cache/apt/archives/partial", "var/lib/dpkg/updates")
            .forEach { assertTrue("/$it", File(rootfs, it).isDirectory) }
    }

    @Test
    fun `an ubuntu rootfs enables universe on the ports archive`() {
        RootfsConfigurator.configure(SandboxDistribution.UBUNTU, rootfs, SandboxMirror.OFFICIAL)

        val sources = File(rootfs, "etc/apt/sources.list").readLines()
        assertEquals(3, sources.size)
        assertTrue(sources.all { it.startsWith("deb http://ports.ubuntu.com/ubuntu-ports noble") })
        assertTrue(sources.all { it.endsWith("main restricted universe multiverse") })
    }

    @Test
    fun `a mirror change rewrites only the package sources`() {
        RootfsConfigurator.configure(SandboxDistribution.ALPINE, rootfs, SandboxMirror.OFFICIAL)
        val resolver = File(rootfs, "etc/resolv.conf").readText()

        RootfsConfigurator.configureSources(SandboxDistribution.ALPINE, rootfs, SandboxMirror.HUAWEI)

        assertEquals(
            "http://mirrors.huaweicloud.com/alpine/v3.21/main\nhttp://mirrors.huaweicloud.com/alpine/v3.21/community\n",
            File(rootfs, "etc/apk/repositories").readText(),
        )
        assertEquals(resolver, File(rootfs, "etc/resolv.conf").readText())
    }

    @Test
    fun `a mirror change replaces stale apt source lists and cached indexes`() {
        RootfsConfigurator.configure(SandboxDistribution.DEBIAN, rootfs, SandboxMirror.OFFICIAL)
        File(rootfs, "etc/apt/sources.list.d/extra.list").apply { parentFile.mkdirs(); writeText("deb http://old example main\n") }
        File(rootfs, "var/lib/apt/lists/old_index").apply { parentFile.mkdirs(); writeText("stale\n") }

        RootfsConfigurator.configureSources(SandboxDistribution.DEBIAN, rootfs, SandboxMirror.ALIYUN)

        assertFalse(File(rootfs, "etc/apt/sources.list.d/extra.list").exists())
        assertFalse(File(rootfs, "var/lib/apt/lists/old_index").exists())
        assertTrue(File(rootfs, "var/lib/apt/lists/partial").isDirectory)
        assertTrue(File(rootfs, "etc/apt/sources.list").readText().allLinesStartWith("deb http://mirrors.aliyun.com/"))
    }

    @Test
    fun `changing the mirror of a rootfs that is not installed changes nothing`() {
        RootfsConfigurator.configureSources(SandboxDistribution.ALPINE, File(rootfs, "missing"), SandboxMirror.TUNA)

        assertFalse(File(rootfs, "missing").exists())
    }

    @Test
    fun `legacy https repositories are rewritten to plain http with signatures intact`() {
        File(rootfs, "etc/apt").mkdirs()
        File(rootfs, "etc/apt/sources.list").writeText("deb https://deb.debian.org/debian trixie main\n")
        File(rootfs, "etc/apk").mkdirs()
        File(rootfs, "etc/apk/repositories").writeText("https://dl-cdn.alpinelinux.org/alpine/v3.21/main\nhttps://example.org/keep\n")

        RootfsConfigurator.usePlainHttp(rootfs)

        assertEquals("deb http://deb.debian.org/debian trixie main\n", File(rootfs, "etc/apt/sources.list").readText())
        assertEquals(
            "http://dl-cdn.alpinelinux.org/alpine/v3.21/main\nhttps://example.org/keep\n",
            File(rootfs, "etc/apk/repositories").readText(),
        )
    }

    private fun String.allLinesStartWith(prefix: String): Boolean =
        lineSequence().filter { it.isNotBlank() }.all { it.startsWith(prefix) }
}
