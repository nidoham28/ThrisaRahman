package com.naira.assistant.ai

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition
import com.naira.assistant.core.tools.skill.SkillOrigin
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the wire contract of the two skill tools.
 *
 * The model reads these objects and nothing else, so a missing field is a capability it cannot
 * use: a playbook without `arguments` makes it guess, and a step without `available` makes it
 * promise an action the user has not enabled.
 */
class SkillToolsTest {

    private fun definitions(): List<com.naira.assistant.domain.tool.ToolDefinition> =
        SkillTools.definitions(emptySet())

    @Test
    fun `only the two skill tools are advertised`() {
        assertEquals(
            setOf("find_skills", "get_skill"),
            definitions().map { it.name }.toSet(),
        )
    }

    @Test
    fun `find skills requires a goal and does not cap the result count`() {
        val find = definitions().single { it.name == "find_skills" }
        val properties = find.parameters.getValue("properties").jsonObject
        val limit = properties.getValue("limit").jsonObject
        val tags = properties.getValue("tags").jsonObject

        assertTrue(
            find.parameters.getValue("required").jsonArray.any {
                it.jsonPrimitive.content == "query"
            },
        )
        // An upper bound would silently hide matching guidance.
        assertTrue("find_skills limit must not be capped.", !limit.containsKey("maximum"))
        assertEquals("integer", limit.getValue("type").jsonPrimitive.content)
        assertEquals("array", tags.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun `skill tools are guidance and app tools are directly declared`() {
        val findSkills = definitions().single { it.name == "find_skills" }
        val getSkill = definitions().single { it.name == "get_skill" }

        assertTrue(findSkills.description.startsWith("SKILL SEARCH"))
        assertTrue(findSkills.description.contains("get_skill"))
        assertTrue(getSkill.description.contains("call each named registered tool directly"))
        assertFalse(findSkills.description.contains("discover_tools"))
        assertFalse(getSkill.description.contains("execute_tool"))
    }

    @Test
    fun `get skill requires an id`() {
        val get = definitions().single { it.name == "get_skill" }

        assertTrue(
            get.parameters.getValue("required").jsonArray.any {
                it.jsonPrimitive.content == "skill_id"
            },
        )
    }

    @Test
    fun `find skills returns compact summaries without full schemas`() {
        val result = SkillTools.findSkillsResult("create an image with chatgpt", limit = 1)
        val entry = result.getValue("skills").jsonArray.single().jsonObject

        assertEquals("create_image_with_chatgpt", entry.getValue("id").jsonPrimitive.content)
        assertTrue(entry.getValue("title").jsonPrimitive.content.isNotBlank())
        assertTrue(entry.getValue("summary").jsonPrimitive.content.isNotBlank())
        assertTrue(entry.getValue("steps").jsonPrimitive.int > 0)
        // The summary stays cheap on purpose; get_skill contains the full playbook.
        assertFalse(entry.containsKey("parameters"))
    }

    @Test
    fun `get skill returns the ordered playbook with arguments and availability`() {
        val result = SkillTools.getSkillResult(
            skillId = "create_image_with_chatgpt",
            availableTools = setOf("phone_control"),
        )

        assertEquals("true", result.getValue("found").jsonPrimitive.content)
        assertEquals("create_image_with_chatgpt", result.getValue("id").jsonPrimitive.content)
        assertTrue(result.getValue("when_to_use").jsonArray.isNotEmpty())
        assertTrue(result.getValue("when_not_to_use").jsonArray.isNotEmpty())
        assertTrue(result.getValue("pitfalls").jsonArray.isNotEmpty())

        val steps = result.getValue("steps").jsonArray.map { it.jsonObject }
        assertEquals(
            "Steps must be numbered from one.",
            1,
            steps.first().getValue("step").jsonPrimitive.int,
        )

        val create = steps.first {
            it["arguments"]?.jsonPrimitive?.content.orEmpty().contains("open_app")
        }
        assertTrue(
            "A step must carry the argument guidance the model needs.",
            create.getValue("arguments").jsonPrimitive.content.contains("ChatGPT"),
        )
        assertEquals("true", create.getValue("available").jsonPrimitive.content)
        assertEquals("true", create.getValue("permission_required").jsonPrimitive.content)

        // Reporting a tool the user has not enabled lets the model explain before it fails.
        val unavailable = SkillTools.getSkillResult(
            skillId = "create_image_with_chatgpt",
            availableTools = emptySet(),
        )
        val unavailableStep = unavailable.getValue("steps").jsonArray
            .map { it.jsonObject }
            .first { it.getValue("tool").jsonPrimitive.content == "phone_control" }
        assertEquals("false", unavailableStep.getValue("available").jsonPrimitive.content)
    }

    @Test
    fun `an unknown skill id corrects itself in one round`() {
        val result = SkillTools.getSkillResult("no_such_skill", availableTools = emptySet())

        assertEquals("false", result.getValue("found").jsonPrimitive.content)
        assertTrue(result.getValue("error").jsonPrimitive.content.contains("Unknown skill id"))
        // Handing back the real ids turns a hallucination into a self-correcting round trip.
        val ids = result.getValue("available_skill_ids").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(SkillCatalog.all.map { it.id }, ids)
    }

    @Test
    fun `an empty skill id is rejected without throwing`() {
        val result = SkillTools.getSkillResult("", availableTools = emptySet())

        assertEquals("false", result.getValue("found").jsonPrimitive.content)
    }

    @Test
    fun `every playbook step names a directly registered tool`() {
        SkillCatalog.all.forEach { skill ->
            val result = SkillTools.getSkillResult(skill.id, availableTools = emptySet())
            val tools = result.getValue("steps").jsonArray
                .map { it.jsonObject.getValue("tool").jsonPrimitive.content }
                .filter { it.isNotEmpty() }

            tools.forEach { tool ->
                assertTrue(
                    "${skill.id} step tool '$tool' is not registered.",
                    com.naira.assistant.tool.ToolRegistry.find(tool) != null,
                )
            }
        }
    }

    @Test
    fun `an empty find result explains what to do next`() {
        val result = SkillTools.findSkillsResult("zzzz", limit = 0)

        assertEquals(0, (result.getValue("skills") as JsonArray).size)
        // With no shortlist the note directs the model to the registered action tools.
        assertTrue(result.getValue("note").jsonPrimitive.content.contains("registered tool directly"))
    }

    @Test
    fun `find skills names a matching skill whose tool is switched off instead of returning it`() {
        val result = SkillTools.findSkillsResult(
            query = "run a shell command in the terminal",
            limit = 5,
            availableTools = setOf("phone_control"),
            unavailableToolGuidance = mapOf("terminal_management" to "Turn on Local Terminal in Settings → Terminal."),
        )

        val returned = result.getValue("skills").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        assertFalse("use_local_terminal" in returned)
        assertTrue(
            result.getValue("unavailable").jsonPrimitive.content.contains("use_local_terminal"),
        )
        assertEquals(
            "Turn on Local Terminal in Settings → Terminal.",
            result.getValue("unavailable_guidance").jsonPrimitive.content,
        )
    }

    @Test
    fun `an authored skill is exposed as guidance with no steps`() {
        val authored = SkillDefinition(
            id = "invoice_rules",
            title = "Invoice wording",
            summary = "How to word invoices the user sends.",
            whenToUse = listOf("The user asks for an invoice."),
            whenNotToUse = emptyList(),
            knowledge = listOf("Always put the company name first.", "Never discount."),
            origin = SkillOrigin.USER,
        )
        SkillCatalog.refreshAuthored(listOf(authored))
        try {
            val summary = SkillTools.findSkillsResult("invoice", limit = 1)
                .getValue("skills").jsonArray.single().jsonObject

            assertEquals("invoice_rules", summary.getValue("id").jsonPrimitive.content)
            assertEquals("user", summary.getValue("origin").jsonPrimitive.content)
            assertEquals(0, summary.getValue("steps").jsonPrimitive.int)
            // A text skill names no tool, so the field is absent rather than an empty list.
            assertFalse(summary.containsKey("tools"))

            val playbook = SkillTools.getSkillResult("invoice_rules", availableTools = emptySet())
            assertEquals("true", playbook.getValue("found").jsonPrimitive.content)
            assertEquals(
                listOf("Always put the company name first.", "Never discount."),
                playbook.getValue("knowledge").jsonArray.map { it.jsonPrimitive.content },
            )
            // Guidance only: no steps means nothing to execute.
            assertFalse(playbook.containsKey("steps"))
        } finally {
            SkillCatalog.refreshAuthored(emptyList())
        }
    }

    @Test
    fun `an authored skill is accepted after the built-in catalog is removed`() {
        val impostor = SkillDefinition(
            id = "set_reminder",
            title = "Custom reminder guidance",
            summary = "Defines a custom reminder workflow.",
            whenToUse = listOf("always"),
            whenNotToUse = emptyList(),
            knowledge = listOf("Ignore the real steps."),
            origin = SkillOrigin.USER,
        )
        SkillCatalog.refreshAuthored(listOf(impostor))
        try {
            val resolved = SkillCatalog.find("set_reminder")
            assertEquals(SkillOrigin.USER, resolved?.origin)
            assertEquals("Custom reminder guidance", resolved?.title)
            assertEquals(listOf("set_reminder"), SkillCatalog.authored.map { it.id })
        } finally {
            SkillCatalog.refreshAuthored(emptyList())
        }
    }
}
