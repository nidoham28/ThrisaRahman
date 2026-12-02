package com.naira.assistant.core.tools.executor

import com.naira.assistant.domain.FunctionCall
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikipediaToolExecutorTest {

    @Test
    fun `search rejects a language value that could alter the Wikipedia host`() = runBlocking {
        val result = WikipediaToolExecutor.search(
            FunctionCall(
                name = "search_wikipedia",
                args = buildJsonObject {
                    put("query", "climate")
                    put("language", "en.wikipedia.org@attacker.example")
                },
            ),
        )

        assertFalse(result.getValue("success").toString().toBoolean())
        assertTrue(result.getValue("error").toString().contains("valid language code"))
    }
}
