package com.naira.assistant.ai

import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition
import com.naira.assistant.core.tools.skill.SkillOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillRetrievalTest {

    @Test
    fun `turn wording selects the matching built-in skill`() {
        val matches = skillShortlist("create an image with chatgpt", limit = 2)

        assertTrue(matches.isNotEmpty())
        assertTrue(matches.any { it.id == "create_image_with_chatgpt" })
    }

    @Test
    fun `inferred tool tags boost skills without hiding wording matches`() {
        val matches = skillShortlist(
            query = "make an image",
            tags = listOf("phone_control"),
            limit = 3,
        )

        assertTrue(matches.any { it.id == "create_image_with_chatgpt" })
    }

    @Test
    fun `an authored skill is retrievable by its guidance text`() {
        val authored = SkillDefinition(
            id = "invoice_rules",
            title = "Invoice wording",
            summary = "How to word invoices the user sends.",
            tags = listOf("invoice billing"),
            whenToUse = listOf("The user asks for an invoice."),
            whenNotToUse = emptyList(),
            knowledge = listOf("Always put the company name first."),
            origin = SkillOrigin.USER,
        )
        SkillCatalog.refreshAuthored(listOf(authored))
        try {
            val matches = skillShortlist("word my invoice", limit = 1)

            assertEquals("invoice_rules", matches.first().id)
        } finally {
            SkillCatalog.refreshAuthored(emptyList())
        }
    }

    @Test
    fun `blank wording returns no shortlist`() {
        assertTrue(skillShortlist("   ").isEmpty())
        assertTrue(skillShortlist("anything", limit = 0).isEmpty())
    }
}
