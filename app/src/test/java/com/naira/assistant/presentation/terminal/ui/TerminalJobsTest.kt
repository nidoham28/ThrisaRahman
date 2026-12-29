package com.naira.assistant.presentation.terminal.ui

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins parsing of the `shell_job_list` envelope shown on the terminal screen. */
class TerminalJobsTest {

    @Test
    fun `job list entries map to summaries with live state detected`() {
        val raw = Json.parseToJsonElement(
            """
            {"server":"Local Sandbox","jobs":[
              {"job_id":"job-1","command":"sleep 60","description":"wait","state":"running",
               "output_bytes":123,"exit_code":null,"error_message":null},
              {"job_id":"job-2","command":"false","description":"","state":"failed",
               "output_bytes":12,"exit_code":1,"error_message":"boom"}
            ],"has_more":false,"next_offset":2,"total":2}
            """.trimIndent(),
        ).toString()

        val jobs = TerminalJobList.parse(raw)

        assertEquals(2, jobs.size)
        assertEquals("job-1", jobs[0].jobId)
        assertEquals("wait", jobs[0].description)
        assertTrue(TerminalJobList.isLive(jobs[0].state))
        assertEquals(123L, jobs[0].outputBytes)
        assertEquals("job-2", jobs[1].jobId)
        assertFalse(TerminalJobList.isLive(jobs[1].state))
        assertEquals(1, jobs[1].exitCode)
        assertEquals("boom", jobs[1].errorMessage)
    }

    @Test
    fun `a malformed or error envelope yields no jobs instead of throwing`() {
        assertTrue(TerminalJobList.parse("not json").isEmpty())
        assertTrue(TerminalJobList.parse("""{"error":"error","message":"nope"}""").isEmpty())
        assertTrue(TerminalJobList.parse("""{"server":"Local Sandbox","jobs":[]}""").isEmpty())
    }
}
