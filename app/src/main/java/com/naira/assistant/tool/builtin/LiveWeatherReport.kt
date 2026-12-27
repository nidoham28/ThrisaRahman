package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.Serializable

const val LIVE_WEATHER_REPORT_TOOL_NAME = "live_weather_report"

@Serializable
data class LiveWeatherReportArgs(
    @property:LLMDescription("City/place name; include country to disambiguate.")
    val location: String,
)

fun liveWeatherReportToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = LIVE_WEATHER_REPORT_TOOL_NAME,
        description = """
            - **Purpose:** Returns current conditions, 12-hour details, and a 3-day forecast for a location.
            - **Mandatory trigger:** The user asks for current weather or a near-term forecast for a place.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Do not use for general climate or meteorology questions; never guess current conditions.
            - **Prerequisites:** A specific `location` is required; clarify ambiguous places. A WeatherAPI key must be configured in Settings.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "location" to ToolProperty("string", "City/place name; include country to disambiguate."),
            ),
            required = listOf("location"),
        ),
    ),
)
