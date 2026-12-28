package com.naira.assistant.sandbox.packages

import com.naira.assistant.sandbox.SandboxManager
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pins the parts of package management that run on the host: reading what is installed, keeping
 * the base userland safe from removal, and the Alpine world/explicit-package bookkeeping.
 */
class PackageManagementTest {

    private lateinit var rootfs: File
    private lateinit var cache: File

    /** A guest command that always succeeds; no test here may reach a real package download. */
    private val successful = SandboxManager.SandboxResult(stdout = "", stderr = "", exitCode = 0)

    @Before
    fun createDirectories() {
        rootfs = Files.createTempDirectory("naira-pkg-rootfs").toFile()
        cache = Files.createTempDirectory("naira-pkg-cache").toFile()
    }

    @After
    fun deleteDirectories() {
        rootfs.deleteRecursively()
        cache.deleteRecursively()
    }

    private fun write(path: String, text: String): File =
        File(rootfs, path).apply { parentFile?.mkdirs(); writeText(text) }

    @Test
    fun `apt lists the installed packages with size and a multi-line description`() {
        write(
            "var/lib/dpkg/status",
            """
            Package: bash
            Status: install ok installed
            Version: 5.2.15-2+b7
            Architecture: arm64
            Installed-Size: 6500
            Description: GNU Bourne Again SHell
             bash is a sh-compatible command language interpreter.

            Package: libc6
            Status: install ok unpacked
            Version: 2.36-9+deb12u7
            Architecture: arm64

            Package: foreign
            Status: install ok installed
            Version: 1.0
            Architecture: all

            """.trimIndent(),
        )
        val apt = ProotAptPackages(rootfs) { _, _, _ -> successful }

        val packages = apt.list()

        // Only fully installed packages count, and arm64 or all never appear in the display name.
        assertEquals(listOf("bash", "foreign"), packages.map { it.name })
        val bash = packages.first()
        assertEquals("5.2.15-2+b7", bash.version)
        assertEquals(6500L * 1024, bash.sizeBytes)
        assertEquals("GNU Bourne Again SHell\nbash is a sh-compatible command language interpreter.", bash.description)
    }

    @Test
    fun `apt records the base userland and refuses to remove any of it`() = runBlocking {
        write(
            "var/lib/dpkg/status",
            "Package: bash\nStatus: install ok installed\nVersion: 5.2\nArchitecture: arm64\n\n" +
                "Package: coreutils\nStatus: install ok installed\nVersion: 9.1\nArchitecture: arm64\n\n",
        )
        AptPackageBase.prepare(rootfs)
        val apt = ProotAptPackages(rootfs) { _, _, _ -> successful }

        assertEquals(listOf("bash", "coreutils"), File(rootfs, "etc/naira/apt-base-packages").readLines())
        assertFalse(apt.remove("bash"))
        assertEquals("Refusing to remove base or essential package: bash", apt.lastError)
    }

    @Test
    fun `an essential package is protected even when it is not in the base list`() = runBlocking {
        write(
            "var/lib/dpkg/status",
            "Package: dash\nStatus: install ok installed\nVersion: 0.5.12\nArchitecture: arm64\nEssential: yes\n\n",
        )
        AptPackageBase.prepare(rootfs)
        val apt = ProotAptPackages(rootfs) { _, _, _ -> successful }
        // The base list was captured with dash already present, so clear it to isolate the essential rule.
        write("etc/naira/apt-base-packages", "")

        assertFalse(apt.remove("dash"))
        assertEquals("Refusing to remove base or essential package: dash", apt.lastError)
    }

    @Test
    fun `apt rejects an invalid name and an unknown package before changing anything`() = runBlocking {
        val executed = mutableListOf<String>()
        val apt = ProotAptPackages(rootfs) { command, _, _ ->
            executed += command
            successful
        }

        assertFalse(apt.install("not a name!"))
        assertEquals("Invalid package name: not a name!", apt.lastError)
        assertTrue("An invalid name must never reach the guest.", executed.isEmpty())

        assertFalse(apt.install("does-not-exist:arm64"))
        assertTrue(apt.lastError.orEmpty().startsWith("Package not found: does-not-exist:arm64"))
        assertTrue(executed.none { "install --" in it })
    }

    @Test
    fun `apk lists the installed packages from the apk database`() {
        write(
            "lib/apk/db/installed",
            "P:bash\nV:5.2.15-r0\nT:The GNU Bourne Again shell\n\nP:busybox\nV:1.36.1-r0\nT:Size optimized toolbox\n\n",
        )
        val apk = ProotAlpinePackages(rootfs, cache, execute = { _, _, _ -> successful })

        val packages = apk.list()

        assertEquals(listOf("bash", "busybox"), packages.map { it.name })
        assertEquals("5.2.15-r0", packages[0].version)
        assertEquals("The GNU Bourne Again shell", packages[0].description)
    }

    @Test
    fun `apk refuses to remove a base package and reports an invalid name`() = runBlocking {
        write("etc/apk/world", "busybox\n")
        write("lib/apk/db/installed", "P:busybox\nV:1.36.1-r0\n\n")
        val executed = mutableListOf<String>()
        val apk = ProotAlpinePackages(rootfs, cache, execute = { command, _, _ ->
            executed += command
            successful
        })

        assertFalse(apk.remove("busybox"))
        assertEquals("Refusing to remove base package: busybox", apk.lastError)
        assertTrue(executed.isEmpty())

        assertFalse(apk.install("rm -rf"))
        assertEquals("Invalid package name: rm -rf", apk.lastError)
    }

    @Test
    fun `removing a package that is not installed succeeds without running apk`() = runBlocking {
        // python3 is listed in the world but was never installed; busybox anchors the base set.
        write("etc/apk/world", "busybox\npython3\n")
        write("lib/apk/db/installed", "P:busybox\nV:1.36.1-r0\n\n")
        val executed = mutableListOf<String>()
        val apk = ProotAlpinePackages(rootfs, cache, execute = { command, _, _ ->
            executed += command
            successful
        })

        assertTrue(apk.remove("python3"))

        assertTrue("Nothing to remove, so apk must not run.", executed.isEmpty())
        assertEquals("busybox\n", File(rootfs, "etc/apk/world").readText())
    }

    @Test
    fun `alpine bookkeeping keeps the base world apart from explicitly installed packages`() {
        write("etc/apk/world", "busybox\n")
        write("lib/apk/db/installed", "P:busybox\nV:1.36.1-r0\n\n")
        val store = AlpinePackageMetadataStore(rootfs)

        store.ensurePackageMetadata()
        assertEquals(setOf("busybox"), store.readBaseWorld())
        assertTrue(store.isBasePackage("busybox"))
        assertFalse(store.isBasePackage("git"))

        store.addExplicitPackage("git")
        store.addExplicitPackage("curl")

        assertEquals(listOf("git", "curl"), store.readExplicitPackages().toList())
        assertEquals("busybox\ngit\ncurl\n", File(rootfs, "etc/apk/world").readText())
        assertEquals("git\ncurl\n", File(rootfs, "etc/naira/explicit-packages").readText())
    }

    @Test
    fun `a legacy rootfs without bookkeeping migrates its world into explicit packages`() {
        write("etc/apk/world", "busybox\npython3\n")
        write("lib/apk/db/installed", "P:busybox\nV:1.36.1-r0\n\nP:python3\nV:3.12.0-r0\n\n")

        AlpinePackageMetadataStore(rootfs).ensurePackageMetadata()

        assertEquals(listOf("python3"), AlpinePackageMetadataStore(rootfs).readExplicitPackages().toList())
    }

    @Test
    fun `package names are restricted to the characters apk accepts`() {
        val store = AlpinePackageMetadataStore(rootfs)

        assertEquals("py3-pip", store.sanitizePackageName("  py3-pip "))
        for (invalid in listOf("rm -rf", "", "../x", "a;b")) {
            try {
                store.sanitizePackageName(invalid)
                throw AssertionError("Expected '$invalid' to be rejected")
            } catch (expected: IllegalArgumentException) {
                assertEquals("Invalid package name: $invalid", expected.message)
            }
        }
    }
}
