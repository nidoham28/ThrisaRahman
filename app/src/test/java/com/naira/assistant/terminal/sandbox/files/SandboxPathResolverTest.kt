package com.naira.assistant.terminal.sandbox.files

import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The sandbox side of the Sandbox switch. `/mnt/shared` is the only guest path that could leave
 * the sandbox, so while the switch is on, or the storage permission is missing, it must stay
 * closed; with both in place it resolves inside the granted directory and no further.
 */
class SandboxPathResolverTest {

    private lateinit var rootfs: File
    private lateinit var home: File
    private lateinit var storage: File

    @Before
    fun createDirectories() {
        fun temporary(name: String) = Files.createTempDirectory(name).toFile()
        rootfs = temporary("sandbox-rootfs")
        home = temporary("sandbox-home")
        storage = temporary("sandbox-storage")
    }

    @After
    fun deleteDirectories() {
        listOf(rootfs, home, storage).forEach { it.deleteRecursively() }
    }

    @Test
    fun `shared storage is refused and says how the user opens it`() {
        rootfs.resolve("mnt/shared").mkdirs()

        val resolver = resolver(sharedStorage = null)
        val error = assertThrows(SecurityException::class.java) {
            resolver.resolvePath("/mnt/shared/Download/notes.txt")
        }

        assertEquals(SandboxSharedStorageAccess.SHARED_STORAGE_UNREACHABLE, error.message)
        // A closed mount never falls back to the empty directory inside the rootfs.
        assertThrows(SecurityException::class.java) { resolver.resolvePath("/mnt/shared") }
        // The sandbox itself is untouched by the refusal.
        assertEquals(File(home, "notes.txt"), resolver.resolvePath("/home/naira/notes.txt"))
    }

    @Test
    fun `shared storage resolves inside the granted directory`() {
        storage.resolve("Download").mkdirs()
        storage.resolve("Download/notes.txt").writeText("hi")

        val resolved = resolver(storage).resolvePath("/mnt/shared/Download/notes.txt")

        assertEquals(File(storage.canonicalFile, "Download/notes.txt"), resolved)
    }

    @Test
    fun `shared storage is its own root, so nothing climbs above it`() {
        // The resolver treats every mount like a chroot: a parent segment at its top is a traversal
        // error, never the directory the host keeps around it.
        val error = assertThrows(IllegalArgumentException::class.java) {
            resolver(storage).resolvePath("/mnt/shared/../..")
        }
        assertTrue(error.message.orEmpty().contains("Path traversal"))

        // Inside the mount, parent segments still resolve normally.
        assertEquals(
            File(storage.canonicalFile, "Notes"),
            resolver(storage).resolvePath("/mnt/shared/Download/../Notes"),
        )
    }

    private fun resolver(sharedStorage: File?) =
        SandboxPathResolver(rootfs, home, "/home/naira", "/mnt/shared") { sharedStorage }
}
