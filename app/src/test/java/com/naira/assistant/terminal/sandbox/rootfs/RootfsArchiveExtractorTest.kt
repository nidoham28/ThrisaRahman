package com.naira.assistant.terminal.sandbox.rootfs

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pins how a rootfs archive is unpacked: guest-aware paths, unsafe names dropped, links copied. */
class RootfsArchiveExtractorTest {

    private lateinit var dest: File
    private lateinit var outside: File

    @Before
    fun createDirectories() {
        val parent = Files.createTempDirectory("rootfs-parent").toFile()
        parent.deleteOnExit()
        outside = parent
        dest = File(parent, "rootfs").apply { mkdir() }
    }

    @After
    fun deleteDirectories() {
        outside.deleteRecursively()
    }

    private fun extract(vararg entries: Pair<TarArchiveEntry, ByteArray>) {
        val bytes = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { gzip ->
                TarArchiveOutputStream(gzip).use { tar ->
                    entries.forEach { (entry, payload) ->
                        tar.putArchiveEntry(entry.apply { size = payload.size.toLong() })
                        tar.write(payload)
                        tar.closeArchiveEntry()
                    }
                }
            }
        }.toByteArray()
        TarArchiveInputStream(GZIPInputStream(ByteArrayInputStream(bytes))).use { tar ->
            RootfsArchiveExtractor.extract(tar, dest)
        }
    }

    /** Tar mode bits of a regular file: type 0100000 plus the permission bits. */
    private fun regularFileMode(permissions: Int) = 0b100_000_000_000_000 or permissions
    private val modeRead = regularFileMode(0b110_100_100) // 0644
    private val modeExecute = regularFileMode(0b111_101_101) // 0755

    private fun file(name: String, content: String, mode: Int = modeRead) =
        TarArchiveEntry(name).apply { this.mode = mode } to content.toByteArray()

    @Test
    fun `entries are unpacked into the rootfs`() {
        extract(
            TarArchiveEntry("etc/") to ByteArray(0),
            file("etc/hostname", "naira\n"),
            file("usr/bin/tool", "#!/bin/sh\n", mode = modeExecute),
            file("usr/bin/plain", "x"),
        )

        assertEquals("naira\n", File(dest, "etc/hostname").readText())
        assertEquals("#!/bin/sh\n", File(dest, "usr/bin/tool").readText())
        assertTrue(File(dest, "usr/bin/tool").canExecute())
        // The executable bit of a plain file is left as the host created it.
        assertTrue(File(dest, "usr/bin/plain").isFile)
    }

    @Test
    fun `names that would escape the rootfs are skipped`() {
        // The tar writer strips a leading slash unless told to keep it; a hostile archive keeps it.
        extract(
            file("../escape.txt", "x"),
            TarArchiveEntry("/absolute.txt", true) to "x".toByteArray(),
            file("ok/../fine.txt", "x"),
            file("ok/fine.txt", "y"),
        )

        assertFalse("The parent directory must stay untouched.", File(outside, "escape.txt").exists())
        assertFalse(File(dest, "absolute.txt").exists())
        assertFalse(File(outside, "absolute.txt").exists())
        assertFalse("Any parent segment is refused, even one that would land back inside.", File(dest, "fine.txt").exists())
        assertEquals("y", File(dest, "ok/fine.txt").readText())
    }

    @Test
    fun `a hard link becomes a copy of its target with the same content`() {
        val link = TarArchiveEntry("usr/hostname-link", TarConstants.LF_LINK).apply { linkName = "etc/hostname" }

        extract(file("etc/hostname", "naira\n"), link to ByteArray(0))

        assertEquals("naira\n", File(dest, "usr/hostname-link").readText())
    }

    @Test
    fun `an archive entry replaces an earlier file of the same name`() {
        extract(file("etc/motd", "first\n"), file("etc/motd", "second\n"))

        assertEquals("second\n", File(dest, "etc/motd").readText())
    }

    @Test
    fun `an archive entry that conflicts with a directory is rejected`() {
        try {
            extract(TarArchiveEntry("etc/") to ByteArray(0), file("etc", "not a directory\n"))
            throw AssertionError("Expected the conflicting entry to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().startsWith("Archive entry conflicts with a directory: "))
        }
    }
}
