package com.naira.assistant.terminal.sandbox.files

import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import com.naira.assistant.terminal.sandbox.files.SandboxFileReader.fileRead
import com.naira.assistant.terminal.sandbox.files.SandboxFileSearch.fileGlob
import com.naira.assistant.terminal.sandbox.files.SandboxFileSearch.fileGrep
import com.naira.assistant.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.terminal.tool.result.ShellLimits
import com.naira.assistant.terminal.tool.result.edit.ShellFileEdits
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
 * Pins the read-only sandbox file tools that run on the host without PRoot: bounded reads with a
 * hash, and glob/grep searches that stay inside the sandbox and skip version-control directories.
 */
class SandboxFileSearchTest {

    private lateinit var rootfs: File
    private lateinit var home: File
    private lateinit var resolver: SandboxPathResolver

    @Before
    fun createSandbox() {
        rootfs = Files.createTempDirectory("naira-files-rootfs").toFile()
        home = Files.createTempDirectory("naira-files-home").toFile()
        resolver = SandboxPathResolver(rootfs, home, "/home/naira", "/mnt/shared") { null }
    }

    @After
    fun deleteSandbox() {
        rootfs.deleteRecursively()
        home.deleteRecursively()
    }

    private fun write(path: String, text: String): File =
        File(home, path).apply { parentFile?.mkdirs(); writeText(text) }

    @Test
    fun `a bounded read returns content, totals and the hash of the whole file`() = runBlocking {
        write("notes.txt", "hello\nworld\n")

        val whole = resolver.fileRead("/home/naira/notes.txt", offset = 0, limit = 0)
        val tail = resolver.fileRead("/home/naira/notes.txt", offset = 6, limit = 5)

        assertEquals("hello\nworld\n", whole.content)
        assertEquals(2, whole.lines)
        assertEquals(2, whole.totalLines)
        assertEquals(12L, whole.totalBytes)
        assertEquals(12L, whole.bytesRead)
        assertEquals(ShellFileEdits.sha256("hello\nworld\n".toByteArray()), whole.sha256)
        assertFalse(whole.truncated)

        assertEquals("world", tail.content)
        assertEquals(6L, tail.offset)
        assertEquals(5L, tail.limit)
        assertTrue(tail.truncated)
    }

    @Test
    fun `reading a missing file fails with the guest path`() = runBlocking {
        try {
            resolver.fileRead("/home/naira/none.txt", 0, 0)
            throw AssertionError("Expected the missing file to be reported")
        } catch (expected: IllegalStateException) {
            assertEquals("File not found: /home/naira/none.txt", expected.message)
        }
    }

    @Test
    fun `glob finds files below the base path and skips version-control directories`() = runBlocking {
        write("a.txt", "a")
        write("src/deep.txt", "d")
        write("b.md", "b")
        write(".git/hidden.txt", "h")

        val (texts, truncated) = resolver.fileGlob("**/*.txt", "/home/naira", "/home/naira", null)
        val byName = resolver.fileGlob("*.md", "/home/naira", "/home/naira", depth = 1)

        assertEquals(setOf("/home/naira/a.txt", "/home/naira/src/deep.txt"), texts.toSet())
        assertFalse(truncated)
        assertEquals(listOf("/home/naira/b.md"), byName.first)
    }

    @Test
    fun `grep reports line numbers and narrows with a file glob`() = runBlocking {
        write("notes.txt", "hello\nworld\n")
        write("other.md", "world\n")

        val all = resolver.fileGrep("wor.d", "/home/naira", "/home/naira", "", ShellGrepOptions()).getOrThrow()
        val markdown = resolver.fileGrep("world", "/home/naira", "/home/naira", "*.md", ShellGrepOptions()).getOrThrow()
        val insensitive = resolver.fileGrep("WORLD", "/home/naira", "/home/naira", "", ShellGrepOptions(caseInsensitive = true))
            .getOrThrow()

        // Directory listing order belongs to the filesystem, so the matches are compared as a set.
        assertEquals(
            setOf("/home/naira/notes.txt" to 2, "/home/naira/other.md" to 1),
            all.matches.map { it.path to it.line }.toSet(),
        )
        assertEquals(listOf("/home/naira/other.md"), markdown.matches.map { it.path })
        assertEquals(2, insensitive.matches.size)
        assertFalse(all.truncated)
    }

    @Test
    fun `grep skips binary and oversized files and says how many were too large`() = runBlocking {
        write("binary.bin", "world\u0000world")
        write("large.log", "world\n".repeat(ShellLimits.FILE_GREP_MAX_FILE_BYTES.toInt() / 6 + 10))

        val result = resolver.fileGrep("world", "/home/naira", "/home/naira", "", ShellGrepOptions()).getOrThrow()

        assertTrue(result.matches.isEmpty())
        assertEquals(1, result.skippedLargeFiles)
    }

    @Test
    fun `searching the closed shared storage mount is refused like any path under it`() = runBlocking {
        val failure = resolver.fileGrep("x", "/mnt/shared", "/mnt/shared", "", ShellGrepOptions())

        assertTrue(failure.isFailure)
        assertTrue(SandboxSharedStorageAccess.isSharedStorageRefusal(failure.exceptionOrNull()?.message))
    }

    @Test
    fun `a closed mount never falls back to the directory of the same name inside the rootfs`() {
        File(rootfs, "mnt/shared").mkdirs()
        File(rootfs, "mnt/shared/inside-rootfs.txt").writeText("not reachable")

        // fileGlob has no catch-all: the resolver's refusal reaches the caller unchanged.
        try {
            runBlocking { resolver.fileGlob("**/*", "/mnt/shared", "/mnt/shared", null) }
            throw AssertionError("Expected the closed mount to be refused")
        } catch (expected: SecurityException) {
            assertEquals(SandboxSharedStorageAccess.SHARED_STORAGE_UNREACHABLE, expected.message)
        }
    }
}
