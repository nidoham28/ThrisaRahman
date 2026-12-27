package com.naira.assistant.core.sound

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.tool.ToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionFactoryTest {

    @Test
    fun `every registered tool is advertised to the live model`() {
        // A tool silently dropped here would be a device action the live model can never
        // call, with no visible error, so nothing may be truncated: not one tool, ever.
        val declarations = VoiceSessionFactory.liveFunctionDeclarations(ToolRegistry.definitions)

        assertEquals(ToolRegistry.definitions.size, declarations.size)
        assertEquals(
            ToolRegistry.definitions.map { it.name }.toSet(),
            declarations.map { it.name }.toSet(),
        )
    }

    @Test
    fun `declarations carry a name, a description and a schema`() {
        val declarations = VoiceSessionFactory.liveFunctionDeclarations(ToolRegistry.definitions)

        assertTrue(declarations.all { it.name.isNotBlank() })
        assertTrue(declarations.all { it.description.isNotBlank() })
        assertTrue(declarations.all { it.parameters.isNotEmpty() })
    }

    @Test
    fun `declarations are sanitised for the live api`() {
        val declarations = VoiceSessionFactory.liveFunctionDeclarations(ToolRegistry.definitions)
        val invalid = declarations.filter { declaration ->
            declaration.parameters.toString().contains("additionalProperties")
        }

        assertTrue(invalid.isEmpty())
    }
}
