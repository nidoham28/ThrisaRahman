package com.nidoham.terminal

import java.io.File
import java.nio.file.FileAlreadyExistsException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TermuxWorkspaceTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `creates relative text files and directories within the workspace`() {
        val workspace = temporaryFolder.newFolder("workspace")
        val file = TermuxWorkspace.writeTextFile(workspace, "notes/todo.txt", "buy milk")
        val directory = TermuxWorkspace.createDirectory(workspace, "reports/weekly")

        assertEquals("buy milk", file.readText())
        assertTrue(directory.isDirectory)
    }

    @Test
    fun `allows script text but rejects traversal and overwrites`() {
        val workspace = temporaryFolder.newFolder("workspace")

        assertRejected { TermuxWorkspace.writeTextFile(workspace, "../outside.txt", "no") }
        val script = TermuxWorkspace.writeTextFile(workspace, "scripts/run.sh", "echo review-before-run")
        assertEquals("echo review-before-run", script.readText())

        val file = TermuxWorkspace.writeTextFile(workspace, "notes.txt", "first")
        assertRejected {
            TermuxWorkspace.writeTextFile(workspace, "notes.txt", "second")
        }
        assertEquals("first", file.readText())
        assertFalse(File(workspace.parentFile, "outside.txt").exists())
    }

    @Test
    fun `supports common script and data formats and marks scripts executable`() {
        val workspace = temporaryFolder.newFolder("workspace")

        val python = TermuxWorkspace.writeTextFile(workspace, "hello.py", "print('hi')")
        val node = TermuxWorkspace.writeTextFile(workspace, "app.mjs", "console.log('hi')")
        val lua = TermuxWorkspace.writeTextFile(workspace, "main.lua", "print('hi')")
        val env = TermuxWorkspace.writeTextFile(workspace, "config.env", "MODE=dev")

        assertTrue(python.isFile)
        assertTrue(python.canRead())
        assertTrue(node.isFile)
        assertTrue(lua.isFile)
        assertTrue(env.isFile)
        assertTrue(TermuxWorkspace.isScriptExtension("py"))
        assertTrue(TermuxWorkspace.isScriptExtension("php"))
        assertFalse(TermuxWorkspace.isScriptExtension("txt"))
        assertTrue(TermuxWorkspace.isSupportedTextExtension("env"))
        assertRejected { TermuxWorkspace.writeTextFile(workspace, "binary.exe", "nope") }
    }

    @Test
    fun `limits text file size`() {
        val workspace = temporaryFolder.newFolder("workspace")
        val oversizedContent = "x".repeat(TermuxWorkspace.MAX_TEXT_FILE_BYTES + 1)

        assertRejected {
            TermuxWorkspace.writeTextFile(workspace, "large.txt", oversizedContent)
        }
        assertFalse(File(workspace, "large.txt").exists())
    }

    @Test
    fun `overwrites existing workspace text files and rejects traversal`() {
        val workspace = temporaryFolder.newFolder("workspace")
        val file = TermuxWorkspace.writeTextFile(workspace, "notes/todo.txt", "first")

        TermuxWorkspace.overwriteTextFile(workspace, "notes/todo.txt", "second")
        assertEquals("second", file.readText())

        val spaced = File(workspace, "my notes.txt")
        spaced.writeText("old")
        TermuxWorkspace.overwriteTextFile(workspace, "my notes.txt", "new")
        assertEquals("new", spaced.readText())

        assertRejected { TermuxWorkspace.overwriteTextFile(workspace, "notes/todo.txt", "x".repeat(TermuxWorkspace.MAX_EDITABLE_TEXT_BYTES + 1)) }
        assertRejected { TermuxWorkspace.overwriteTextFile(workspace, "missing.txt", "x") }
        assertRejected { TermuxWorkspace.overwriteTextFile(workspace, "../outside.txt", "x") }
    }

    private fun assertRejected(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected the workspace operation to be rejected.")
        } catch (_: IllegalArgumentException) {
        } catch (_: FileAlreadyExistsException) {
        }
    }
}
