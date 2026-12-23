package com.k2fsa.sherpa.onnx.mithi

import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MithiMappingTest {
    @Test
    fun englishMappingFoldsDiphthongsAndStripsTies() {
        assertEquals("I", EspeakMapping.english("a^ɪ", british = false))
        assertEquals("W", EspeakMapping.english("a^ʊ", british = false))
        assertEquals("ʧ", EspeakMapping.english("t^ʃ", british = false))
        assertEquals("ʤ", EspeakMapping.english("d^ʒ", british = false))
    }

    @Test
    fun englishMappingConvertsRhoticAndFlap() {
        assertEquals("ɹ", EspeakMapping.english("r", british = false))
        assertEquals("T", EspeakMapping.english("ɾ", british = false))
        assertEquals("t", EspeakMapping.english("ʔ", british = false))
    }

    @Test
    fun genericMappingFoldsDiphthongsAndDropsHyphen() {
        assertEquals("I", EspeakMapping.generic("a^ɪ"))
        assertEquals("ʦ", EspeakMapping.generic("t^s"))
        assertEquals("ʧ", EspeakMapping.generic("t^ʃ"))
        assertEquals("", EspeakMapping.generic("-"))
    }

    @Test
    fun blankInputsStayBlank() {
        assertEquals("", EspeakMapping.english("  ", british = false))
        assertEquals("", EspeakMapping.generic(""))
    }

    @Test
    fun jsonHelpersReadPrimitives() {
        val obj = MithiJson.parse("""{"a": 3, "b": 2.5, "c": [1, 2], "d": "x"}""")
        assertEquals(3, obj.int("a"))
        assertEquals(2.5, obj.double("b"), 0.0001)
        assertEquals(listOf(1, 2), obj.arr("c").ints())
        assertEquals("x", obj.getValue("d").jsonPrimitive.content)
        assertTrue(obj.optInt("missing", 7) == 7)
    }
}
