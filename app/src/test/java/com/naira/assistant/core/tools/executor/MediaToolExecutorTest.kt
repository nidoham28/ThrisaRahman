package com.naira.assistant.core.tools.executor

import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaToolExecutorTest {

    @Test
    fun phoneAlertDurationUsesDefaultAndRejectsOutOfRangeValues() {
        assertEquals(30, MediaToolExecutor.resolvePhoneAlertDuration(null))
        assertEquals(5, MediaToolExecutor.resolvePhoneAlertDuration(5))
        assertEquals(60, MediaToolExecutor.resolvePhoneAlertDuration(60))
        assertNull(MediaToolExecutor.resolvePhoneAlertDuration(4))
        assertNull(MediaToolExecutor.resolvePhoneAlertDuration(61))
    }

    @Test
    fun phoneAlertSoundDefaultsAndNormalizesSupportedPatterns() {
        assertEquals("beep", MediaToolExecutor.resolvePhoneAlertSound(null))
        assertEquals("ring", MediaToolExecutor.resolvePhoneAlertSound(" Ring "))
        assertEquals("urgent", MediaToolExecutor.resolvePhoneAlertSound("URGENT"))
        assertNull(MediaToolExecutor.resolvePhoneAlertSound("unknown"))
    }

    @Test
    fun phoneAlertControlIsExposedToTheAssistant() {
        val tool = requireNotNull(ToolRegistry.find("control_phone_alert"))
        val operation = tool.parameters.getValue("properties").jsonObject
            .getValue("operation").jsonObject.getValue("enum").jsonArray
            .map { it.jsonPrimitive.content }

        assertEquals(setOf("start", "stop"), operation.toSet())
        assertNull(ToolRegistry.find("phone_alert_control"))
        assertNull(ToolRegistry.find("phone_control"))
    }
}
