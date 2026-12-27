package com.naira.assistant.core.tools.skill

import com.naira.assistant.tool.ToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the two properties that make the skill layer safe to expose: every step points at a
 * real tool, and every skill is reachable by a search that describes its goal.
 */
class SkillCatalogTest {

    @Test
    fun `built in skills are registered and identify their origin`() {
        assertEquals(
            listOf("create_image_with_chatgpt", "use_local_terminal"),
            Skills.all.map(SkillDefinition::id),
        )
        val imageSkill = SkillCatalog.find("create_image_with_chatgpt")
        assertEquals(SkillOrigin.BUILT_IN, imageSkill?.origin)
        assertTrue(imageSkill?.tags.orEmpty().contains("image create"))
        assertTrue(imageSkill?.requiredTools?.contains("open_app") == true)

        val terminalSkill = SkillCatalog.find("use_local_terminal")
        assertEquals(SkillOrigin.BUILT_IN, terminalSkill?.origin)
        assertEquals(listOf("shell_list", "shell_exec", "shell_job_wait", "file_read"), terminalSkill?.requiredTools)
    }

    /**
     * The shortlist size these tests treat as the real contract of `find_skills`.
     *
     * It is the tool's own default page, so a skill that is missing from this list is missing
     * from what the model actually receives for an unmodified call.
     */
    private val DEFAULT_SHORTLIST = SkillCatalog.DEFAULT_SEARCH_LIMIT

    @Test
    fun `every skill step names a registered tool`() {
        // A step pointing at a tool that is not registered is a playbook the model can never
        // finish, and it would fail silently at runtime instead of here.
        SkillCatalog.all.forEach { skill ->
            skill.requiredTools.forEach { tool ->
                assertTrue(
                    "${skill.id} references unregistered tool '$tool'.",
                    ToolRegistry.find(tool) != null,
                )
            }
        }
    }

    @Test
    fun `skill ids are unique and descriptive`() {
        val ids = SkillCatalog.all.map(SkillDefinition::id)

        assertEquals(ids.size, ids.toSet().size)
        ids.forEach { id ->
            assertTrue("'$id' is not snake_case.", Regex("^[a-z][a-z0-9_]*$").matches(id))
            assertTrue("'$id' is blank.", id.isNotBlank())
        }
    }

    @Test
    fun `every skill carries the guidance the model needs to finish a job`() {
        // Built-ins are playbooks, so each one must carry the full guidance set.
        SkillCatalog.all.filter { !it.origin.isEditable }.forEach { skill ->
            assertTrue("${skill.id} has no title.", skill.title.isNotBlank())
            assertTrue("${skill.id} has no summary.", skill.summary.isNotBlank())
            assertTrue("${skill.id} has no steps.", skill.steps.isNotEmpty())
            assertTrue("${skill.id} has no selection rules.", skill.whenToUse.isNotEmpty())
            assertTrue("${skill.id} has no negative rule.", skill.whenNotToUse.isNotEmpty())
            assertTrue("${skill.id} has no pitfalls.", skill.pitfalls.isNotEmpty())
            assertTrue("${skill.id} has no success criteria.", skill.successCriteria.isNotEmpty())
            skill.steps.forEach { step ->
                assertTrue("${skill.id} has a blank step.", step.instruction.isNotBlank())
            }
        }
    }

    @Test
    fun `authored guidance is searchable and readable without any tool`() {
        val authored = SkillDefinition(
            id = "refund_tone",
            title = "Refund email tone",
            summary = "How to word a refund reply.",
            whenToUse = listOf("The user asks for a refund reply."),
            whenNotToUse = emptyList(),
            knowledge = listOf("Apologise once, then state the outcome."),
            origin = SkillOrigin.USER,
        )
        SkillCatalog.refreshAuthored(listOf(authored))
        try {
            // A text skill is found by its own wording, and it contributes no tool names.
            assertEquals("refund_tone", SkillCatalog.search("refund reply", limit = 1).single().id)
            assertTrue(authored.requiredTools.isEmpty())
            assertTrue(authored.isTextOnly)
            // It is reachable by id, which is what get_skill takes.
            assertEquals(authored, SkillCatalog.find("refund_tone"))
            // And it is visible in the inlined-guidance list the prompt reads.
            assertEquals(listOf("refund_tone"), SkillCatalog.authored.map { it.id })
        } finally {
            SkillCatalog.refreshAuthored(emptyList())
        }
    }

    @Test
    fun `clearing authored skills leaves the default skill available`() {
        val authored = SkillDefinition(
            id = "temp_rule",
            title = "Temporary rule",
            summary = "Only present during a test.",
            whenToUse = listOf("never"),
            whenNotToUse = emptyList(),
            knowledge = listOf("Test only."),
            origin = SkillOrigin.USER,
        )
        SkillCatalog.refreshAuthored(listOf(authored))
        assertTrue(SkillCatalog.all.isNotEmpty())

        SkillCatalog.refreshAuthored(emptyList())

        // Sign-out path: no other account's guidance survives a refresh.
        assertEquals(
            listOf("create_image_with_chatgpt", "use_local_terminal"),
            SkillCatalog.all.map(SkillDefinition::id),
        )
        assertTrue(SkillCatalog.authored.isEmpty())
    }

    @Test
    fun `image requests discover the image playbook first`() {
        val skill = SkillCatalog.search("create an image with ChatGPT", limit = 1).single()

        assertEquals("create_image_with_chatgpt", skill.id)
        assertTrue(skill.steps.any { it.tool == "open_app" })
    }

    @Test
    fun `every skill has at least one mandatory step`() {
        // An all-optional playbook tells the model nothing about the order it must follow.
        SkillCatalog.all.forEach { skill ->
            assertTrue(
                "${skill.id} makes every step optional.",
                skill.steps.any { !it.optional },
            )
        }
    }

    @Test
    fun `a search for the whole catalog returns every skill`() {
        // The same rule as tool discovery: "show me everything" may not silently drop a skill.
        val all = SkillCatalog.search("zzz nonsense with no overlap", limit = Int.MAX_VALUE)

        assertEquals(SkillCatalog.all.size, all.size)
        assertEquals(SkillCatalog.all.map(SkillDefinition::id), all.map(SkillDefinition::id))
    }

    @Test
    fun `a zero limit returns nothing instead of everything`() {
        assertTrue(SkillCatalog.search("create an image", limit = 0).isEmpty())
        assertTrue(SkillCatalog.search("create an image", limit = -3).isEmpty())
    }

    @Test
    fun `find is exact and ignores surrounding whitespace`() {
        assertEquals("create_image_with_chatgpt", SkillCatalog.find("  create_image_with_chatgpt  ")?.id)
        assertEquals(null, SkillCatalog.find("Create_Image_With_ChatGPT"))
        assertEquals(null, SkillCatalog.find("no_such_skill"))
    }

    @Test
    fun `a tool reports the skills that explain how to use it`() {
        val phoneUsers = SkillCatalog.skillsUsing("open_app").map(SkillDefinition::id)

        assertTrue("create_image_with_chatgpt" in phoneUsers)
    }

    @Test
    fun `tag search falls back to wording matches when a guessed tag misses`() {
        val byTag = SkillCatalog.search("make a picture", limit = 3, tags = listOf("image create"))
        val byMiss = SkillCatalog.search("create an image", limit = 3, tags = listOf("no_such_tag"))

        assertTrue(byTag.any { it.id == "create_image_with_chatgpt" })
        assertTrue(
            "A guessed tag must not hide a wording match.",
            byMiss.any { it.id == "create_image_with_chatgpt" },
        )
    }

    @Test
    fun `step state reports availability and permission requirements`() {
        val skill = SkillCatalog.skillsUsing("open_app").first()
        val step = skill.steps.first { it.tool == "open_app" }

        val unavailable = SkillCatalog.stepState(step.tool, availableTools = emptySet())
        val available = SkillCatalog.stepState(step.tool, availableTools = setOf("open_app"))

        assertFalse(unavailable.available)
        assertTrue(available.available)
        assertTrue(available.permissionRequired)

        val reasoningStep = SkillCatalog.stepState(null, availableTools = emptySet())
        assertTrue("A reasoning-only step is never unavailable.", reasoningStep.available)
        assertFalse(reasoningStep.permissionRequired)
    }

    @Test
    fun `a skill is runnable only with every tool it needs`() {
        val terminal = SkillCatalog.find("use_local_terminal") ?: error("terminal skill missing")

        assertFalse(SkillCatalog.isRunnable(terminal, setOf("open_app")))
        assertTrue(SkillCatalog.isRunnable(terminal, setOf("open_app", "shell_list", "shell_exec", "shell_job_wait", "file_read")))
        assertTrue(
            "An empty tool set means the caller does not know, so nothing is filtered.",
            SkillCatalog.isRunnable(terminal, emptySet()),
        )
    }

    @Test
    fun `search hides a skill whose tool is not offered only when told what is offered`() {
        // The skills browser passes no tool set and must keep listing every playbook.
        assertTrue(SkillCatalog.search("terminal shell command", limit = 5).any { it.id == "use_local_terminal" })

        // The model-facing search must not return a playbook it cannot execute.
        val offered = SkillCatalog.search(
            "terminal shell command",
            limit = 5,
            availableTools = setOf("open_app", "read_screen", "set_text", "tap_screen"),
        )
        assertFalse(offered.any { it.id == "use_local_terminal" })
        assertEquals(listOf("create_image_with_chatgpt"), offered.map(SkillDefinition::id))
    }
}
