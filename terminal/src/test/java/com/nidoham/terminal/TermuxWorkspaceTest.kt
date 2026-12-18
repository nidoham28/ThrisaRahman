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
    fun `limits text file size`() {
        val workspace = temporaryFolder.newFolder("workspace")
        val oversizedContent = "x".repeat(TermuxWorkspace.MAX_TEXT_FILE_BYTES + 1)

        assertRejected {
            TermuxWorkspace.writeTextFile(workspace, "large.txt", oversizedContent)
        }
        assertFalse(File(workspace, "large.txt").exists())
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
