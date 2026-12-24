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
            listOf("create_image_with_chatgpt", "use_termux_terminal"),
            Skills.all.map(SkillDefinition::id),
        )
        val imageSkill = SkillCatalog.find("create_image_with_chatgpt")
        assertEquals(SkillOrigin.BUILT_IN, imageSkill?.origin)
        assertTrue(imageSkill?.tags.orEmpty().contains("image create"))
        val terminalSkill = SkillCatalog.find("use_termux_terminal")
        assertEquals(SkillOrigin.BUILT_IN, terminalSkill?.origin)
        assertTrue(terminalSkill?.requiredTools?.contains("termux_command") == true)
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
            listOf("create_image_with_chatgpt", "use_termux_terminal"),
            SkillCatalog.all.map(SkillDefinition::id),
        )
        assertTrue(SkillCatalog.authored.isEmpty())
    }

    @Test
    fun `Termux requests discover the terminal playbook first`() {
        val skill = SkillCatalog.search("run a command in the Termux terminal", limit = 1).single()

        assertEquals("use_termux_terminal", skill.id)
        assertTrue(skill.knowledge.any { it.contains("command risk") })
        assertTrue(skill.steps.any { it.tool == "termux_command" })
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
    fun `goals in the user's words find the matching skill`() {
        val cases = mapOf(
            "set an alarm for 6am" to "set_clock_alarm",
            "remind me to call mom tomorrow" to "set_reminder",
            "add meeting to my calendar" to "schedule_event",
            "what is on my schedule" to "review_schedule",
            "add a task to my list" to "manage_todo_task",
            "save a note" to "manage_note",
            "remember my favourite food" to "remember_about_user",
            "write an email" to "draft_email",
            "send a text message" to "send_text_message",
            "turn on the flashlight" to "control_device_toggle",
            "pause the music" to "control_media",
            "open whatsapp" to "open_app_on_device",
            "tap the button in the other app" to "drive_another_app",
            "search wikipedia for a poet" to "look_up_fact",
            "how is the weather today" to "check_weather",
            "play a song on youtube" to "watch_or_listen_stream",
            "live cricket score" to "get_sports_score",
            "who made you" to "describe_assistant",
            "what time is it" to "tell_current_time",
            "calculate 45 times 12" to "calculate_exact",
            "tell me when it finishes" to "report_background_result",
        )

        cases.forEach { (goal, expected) ->
            // find_skills exists to narrow the catalog to a shortlist the model then chooses
            // from, so the contract is "the right skill is on the shortlist", not "the ranker
            // picks one winner". Ranking is keyword-based and deliberately forgiving: an
            // equally-matching term in a shorter skill text would otherwise win outright, and
            // a wrong-but-present result is recoverable once get_skill shows when_not_to_use.
            val shortlist = SkillCatalog.search(goal, limit = DEFAULT_SHORTLIST).map(SkillDefinition::id)
            assertTrue(
                "goal '$goal' returned $shortlist without '$expected'.",
                expected in shortlist,
            )
        }
    }

    @Test
    fun `an unambiguous goal ranks its skill first`() {
        // Where the wording can only mean one thing, the first entry must be the right one so
        // the model does not have to compare candidates.
        assertEquals("set_reminder", SkillCatalog.search("remind me", limit = 1).single().id)
        assertEquals("control_device_toggle", SkillCatalog.search("flashlight", limit = 1).single().id)
        assertEquals("check_weather", SkillCatalog.search("weather", limit = 1).single().id)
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
        assertTrue(SkillCatalog.search("set an alarm", limit = 0).isEmpty())
        assertTrue(SkillCatalog.search("set an alarm", limit = -3).isEmpty())
    }

    @Test
    fun `find is exact and ignores surrounding whitespace`() {
        assertEquals("set_reminder", SkillCatalog.find("  set_reminder  ")?.id)
        assertEquals(null, SkillCatalog.find("Set_Reminder"))
        assertEquals(null, SkillCatalog.find("no_such_skill"))
    }

    @Test
    fun `a tool reports the skills that explain how to use it`() {
        val reminderUsers = SkillCatalog.skillsUsing("reminder_management").map(SkillDefinition::id)
        val calendarUsers = SkillCatalog.skillsUsing("calendar_management").map(SkillDefinition::id)

        assertTrue("set_reminder" in reminderUsers)
        assertTrue("schedule_event" in calendarUsers)
        assertFalse("set_reminder" in calendarUsers)
    }

    @Test
    fun `tag search falls back to wording matches when a guessed tag misses`() {
        val byTag = SkillCatalog.search("make a picture", limit = 3, tags = listOf("image create"))
        val byMiss = SkillCatalog.search("run a command in Termux", limit = 3, tags = listOf("no_such_tag"))

        assertTrue(byTag.any { it.id == "create_image_with_chatgpt" })
        assertTrue(
            "A guessed tag must not hide a wording match.",
            byMiss.any { it.id == "use_termux_terminal" },
        )
    }

    @Test
    fun `step state reports availability and permission requirements`() {
        val skill = SkillCatalog.skillsUsing("multimedia_management").first()
        val step = skill.steps.first { it.tool == "multimedia_management" }

        val unavailable = SkillCatalog.stepState(step.tool, availableTools = emptySet())
        val available = SkillCatalog.stepState(step.tool, availableTools = setOf("multimedia_management"))

        assertFalse(unavailable.available)
        assertTrue(available.available)
        assertFalse(available.permissionRequired)

        val reasoningStep = SkillCatalog.stepState(null, availableTools = emptySet())
        assertTrue("A reasoning-only step is never unavailable.", reasoningStep.available)
        assertFalse(reasoningStep.permissionRequired)
    }
}
