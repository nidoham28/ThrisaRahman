package com.naira.assistant.core.tools.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Guards Agora's Markdown skill library contract: files are app-private `.md` documents, optional
 * descriptions live in `skill_meta.json`, built-ins seed once and stay user-owned afterwards, and
 * every mutation is safe (atomic metadata, no overwrites, rollback on failure).
 */
class SkillManagerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun manager(root: File = temporaryFolder.newFolder("skill_db")): SkillManager =
        SkillManager(root = root, legacyFile = File(temporaryFolder.root, "legacy/skills.json"))

    private fun metadata(root: File): File = File(root, "skill_meta.json")

    private fun metaMap(root: File): Map<String, String> =
        kotlinx.serialization.json.Json.decodeFromString(metadata(root).readText())

    @Test
    fun `built-in Markdown skills are seeded once and never restored after deletion`() {
        val root = temporaryFolder.newFolder("seed")
        val manager = manager(root)

        val seeded = manager.listFiles()
        assertTrue(seeded.any { it.name == "use_local_terminal.md" })
        assertTrue(seeded.any { it.name == "create_image_with_chatgpt.md" })
        assertTrue(seeded.all { it.description.isNotBlank() })
        assertTrue(File(root, "use_local_terminal.md").readText().contains("# Use the local Linux terminal"))

        manager.deleteFile("use_local_terminal.md")
        assertFalse(manager.exists("use_local_terminal.md"))

        // A fresh manager over the same directory must respect the deletion.
        val reopened = manager(root)
        assertFalse(reopened.exists("use_local_terminal.md"))
    }

    @Test
    fun `create read edit patch rename describe and delete keep files and metadata consistent`() {
        val root = temporaryFolder.newFolder("crud")
        val manager = manager(root)

        manager.createFile("refund.md", "# Refund\n\nApologise once.", "Refund tone")
        assertTrue(manager.exists("refund"))
        assertEquals("# Refund\n\nApologise once.", manager.readFile("refund.md"))
        assertEquals("Refund tone", manager.getDescription("refund.md"))
        assertEquals("Refund tone", metaMap(root)["refund.md"])

        manager.editFile("refund.md", content = "# Refund\n\nState the outcome.")
        assertEquals("# Refund\n\nState the outcome.", manager.readFile("refund.md"))

        manager.editFile("refund.md", oldString = "State the outcome.", newString = "State it plainly.")
        assertEquals("# Refund\n\nState it plainly.", manager.readFile("refund.md"))

        manager.editFile("refund.md", newName = "refund_reply.md")
        assertFalse(manager.exists("refund.md"))
        assertTrue(manager.exists("refund_reply.md"))
        assertEquals("Refund tone", metaMap(root)["refund_reply.md"])
        assertFalse(metaMap(root).containsKey("refund.md"))

        manager.editFile("refund_reply.md", description = "Refund reply tone")
        assertEquals("Refund reply tone", manager.getDescription("refund_reply.md"))

        manager.deleteFile("refund_reply.md")
        assertTrue(manager.listFiles().none { it.name.startsWith("refund") })
        assertTrue(metaMap(root).keys.none { it.startsWith("refund") })
    }

    @Test
    fun `create refuses to overwrite a file and rename refuses a duplicate target`() {
        val root = temporaryFolder.newFolder("conflict")
        val manager = manager(root)
        manager.createFile("a.md", "A", "desc A")
        manager.createFile("b.md", "B", "desc B")

        assertThrows(IllegalArgumentException::class.java) {
            manager.createFile("a.md", "overwrite")
        }
        assertThrows(IllegalArgumentException::class.java) {
            manager.editFile("a.md", newName = "b.md", content = "changed")
        }
        assertEquals("A", manager.readFile("a.md"))
        assertEquals("B", manager.readFile("b.md"))
        assertEquals("desc A", metaMap(root)["a.md"])
        assertEquals("desc B", metaMap(root)["b.md"])
    }

    @Test
    fun `empty description removes the catalog entry`() {
        val root = temporaryFolder.newFolder("describe")
        val manager = manager(root)
        manager.createFile("tone.md", "Tone", "Tone rules")

        manager.editFile("tone.md", description = "")

        assertEquals("", manager.getDescription("tone.md"))
        assertFalse(metaMap(root).containsKey("tone.md"))
    }

    @Test
    fun `catalog lists names and descriptions without inlining bodies`() {
        val manager = manager(temporaryFolder.newFolder("catalog"))
        manager.createFile("invoice.md", "# Invoice\n\nSECRET BODY LINE", "Invoice wording")

        val catalog = manager.catalog()

        assertTrue(catalog.startsWith("<available_skills>"))
        assertTrue(catalog.contains("- invoice.md: Invoice wording"))
        assertFalse(catalog.contains("SECRET BODY LINE"))
    }

    @Test
    fun `malformed metadata fails closed without overwriting it or files`() {
        val root = temporaryFolder.newFolder("malformed")
        val manager = manager(root)
        manager.createFile("entry.md", "body", "description")
        metadata(root).writeText("not-json")

        assertThrows(IllegalStateException::class.java) {
            manager.editFile("entry.md", description = "changed")
        }
        assertThrows(IllegalStateException::class.java) {
            manager.renameForTest("entry.md", "renamed.md")
        }
        assertEquals("body", manager.readFile("entry.md"))
        assertFalse(manager.exists("renamed.md"))
        assertEquals("not-json", metadata(root).readText())
    }

    @Test
    fun `interrupted metadata commit restores the backup and drops the temporary file`() {
        val root = temporaryFolder.newFolder("recovery")
        val manager = manager(root)
        manager.createFile("entry.md", "body", "description")
        val backup = File(root, "skill_meta.json.bak")
        val temporary = File(root, "skill_meta.json.tmp")
        assertTrue(metadata(root).renameTo(backup))
        temporary.writeText("partial")

        assertEquals("description", manager.getDescription("entry.md"))
        assertTrue(metadata(root).isFile)
        assertFalse(backup.exists())
        assertFalse(temporary.exists())
    }

    @Test
    fun `legacy structured skills are migrated to Markdown once`() {
        val root = temporaryFolder.newFolder("migrate")
        val legacy = File(temporaryFolder.root, "legacy/skills.json").also { it.parentFile.mkdirs() }
        legacy.writeText(
            """
            [
              {
                "id": "invoice_rules",
                "title": "Invoice rules",
                "summary": "How invoices are worded.",
                "whenToUse": ["The user asks for an invoice."],
                "knowledge": ["Company name first."],
                "pitfalls": ["Never discount."]
              }
            ]
            """.trimIndent(),
        )
        val manager = manager(root)
        manager.listFiles()

        val migrated = File(root, "invoice_rules.md")
        assertTrue(migrated.isFile)
        assertTrue(migrated.readText().contains("# Invoice rules"))
        assertTrue(migrated.readText().contains("- Company name first."))
        assertEquals("How invoices are worded.", manager.getDescription("invoice_rules.md"))
        assertTrue(File(legacy.parentFile, "skills.json.migrated").isFile)
        assertFalse(legacy.exists())

        // Running a second time cannot duplicate the record.
        manager.listFiles()
        assertEquals(1, root.listFiles().orEmpty().count { it.name.startsWith("invoice_rules") })
    }

    @Test
    fun `file names cannot escape the skill directory`() {
        val root = temporaryFolder.newFolder("escape")
        val manager = manager(root)

        manager.createFile("../outside", "content", "desc")

        assertTrue(File(root, ".._outside.md").isFile)
        assertFalse(File(temporaryFolder.root, "outside.md").exists())
    }

    @Test
    fun `built-ins are hidden when a required tool is not offered`() {
        val root = temporaryFolder.newFolder("offer")
        val manager = manager(root)

        val withoutTerminal = manager.listFiles(
            setOf("open_app", "read_screen", "set_text", "tap_screen"),
        )
        assertFalse(withoutTerminal.any { it.name == "use_local_terminal.md" })
        assertTrue(withoutTerminal.any { it.name == "create_image_with_chatgpt.md" })
        assertFalse(
            manager.catalog(setOf("open_app", "read_screen", "set_text", "tap_screen"))
                .contains("use_local_terminal.md"),
        )

        val withTerminal = manager.catalog(setOf("shell_list", "shell_exec", "shell_job_wait", "file_read"))
        assertTrue(withTerminal.contains("use_local_terminal.md"))
    }

    @Test
    fun `all built-in required tools are registered wire names`() {
        BuiltInSkills.all.forEach { builtIn ->
            assertTrue("${builtIn.name} is not a Markdown file", builtIn.name.endsWith(".md"))
            assertTrue("${builtIn.name} has no description", builtIn.description.isNotBlank())
            assertTrue("${builtIn.name} has no content", builtIn.content.isNotBlank())
            builtIn.requiredTools.forEach { tool ->
                assertTrue(
                    "${builtIn.name} references unregistered tool '$tool'.",
                    com.naira.assistant.tool.ToolRegistry.find(tool) != null,
                )
            }
        }
    }
}

/** Rename through the public edit API, kept separate so the test reads clearly. */
private fun SkillManager.renameForTest(name: String, newName: String) {
    editFile(name = name, newName = newName)
}
