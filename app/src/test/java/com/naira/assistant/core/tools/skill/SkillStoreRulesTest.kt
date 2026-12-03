package com.naira.assistant.core.tools.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the rules that keep an authored skill usable: it must be valid before it is saved, it must
 * get a stable id the model can call, and it must never impersonate a built-in or a tool.
 */
class SkillStoreRulesTest {

    @Test
    fun `an authored skill needs a title, a summary, and at least one guidance line`() {
        assertEquals(
            "Enter a title.",
            validateSkillInput(title = " ", summary = "Applies sometimes", knowledge = listOf("rule")),
        )
        assertEquals(
            "Enter a one-line summary.",
            validateSkillInput(title = "Tone", summary = "  ", knowledge = listOf("rule")),
        )
        assertEquals(
            "Add at least one guidance line.",
            validateSkillInput(title = "Tone", summary = "Applies sometimes", knowledge = listOf(" ")),
        )
    }

    @Test
    fun `a complete authored skill is accepted`() {
        assertNull(
            validateSkillInput(
                title = "Refund tone",
                summary = "When I ask for a refund reply",
                knowledge = listOf("Apologise once.", "State the outcome."),
            ),
        )
    }

    @Test
    fun `an over-long title or summary is rejected rather than truncated`() {
        val longTitle = "t".repeat(MAX_SKILL_TITLE_LENGTH + 1)
        val longSummary = "s".repeat(MAX_SKILL_SUMMARY_LENGTH + 1)

        assertTrue(
            validateSkillInput(longTitle, "Applies sometimes", listOf("rule"))!!
                .contains("$MAX_SKILL_TITLE_LENGTH"),
        )
        assertTrue(
            validateSkillInput("Tone", longSummary, listOf("rule"))!!
                .contains("$MAX_SKILL_SUMMARY_LENGTH"),
        )
    }

    @Test
    fun `an id is derived from the title and stays unique`() {
        assertEquals("refund_tone", skillIdFromTitle("Refund Tone", emptySet()))
        assertEquals("refund_tone", skillIdFromTitle("  Refund   Tone!!  ", emptySet()))

        // A collision must never overwrite an existing skill, so the id is suffixed.
        val taken = setOf("refund_tone")
        assertEquals("refund_tone_2", skillIdFromTitle("Refund Tone", taken))
        assertEquals("refund_tone_3", skillIdFromTitle("Refund Tone", taken + "refund_tone_2"))
    }

    @Test
    fun `a non-ascii title still produces a usable id`() {
        // A Bangla title reduces to nothing slug-able; the skill must stay addressable anyway.
        val id = skillIdFromTitle("রিফান্ড", emptySet(), suffix = "abc123")

        assertEquals("skill_abc123", id)
        assertTrue(Regex("^[a-z][a-z0-9_]*$").matches(id))
    }

    @Test
    fun `a stored skill is always text-only and never claims to be built-in`() {
        val stored = StoredSkill(
            id = "invoice_rules",
            title = "Invoice rules",
            summary = "How invoices are worded.",
            knowledge = listOf("Company name first."),
            // A hand-edited file claiming BUILT_IN must not be trusted.
            origin = SkillOrigin.BUILT_IN.name,
        )

        val definition = stored.toDefinition()

        assertTrue("An authored skill must never carry steps.", definition.isTextOnly)
        assertTrue(definition.requiredTools.isEmpty())
        assertEquals(SkillOrigin.USER, definition.origin)
        assertTrue(definition.origin.isEditable)
    }

    @Test
    fun `a stored skill without selection rules still stays reachable`() {
        // Older or hand-written records may omit when_to_use; the summary stands in so the ranker
        // can still surface the skill instead of it becoming invisible guidance.
        val stored = StoredSkill(
            id = "packing",
            title = "Packing list",
            summary = "How to build a packing list for a trip.",
            knowledge = listOf("Start with documents."),
        )

        assertEquals(
            listOf("How to build a packing list for a trip."),
            stored.toDefinition().whenToUse,
        )
    }
}
