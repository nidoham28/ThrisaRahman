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
        description = "Returns current conditions, 12-hour details, and a 3-day forecast for a location. Use when the user asks for current weather or a near-term forecast for a place. A specific location is required (clarify ambiguous places), and a WeatherAPI key must be configured in Settings. Do not use for general climate or meteorology questions, and never guess current conditions.",
        parameters = ToolParameters(
            properties = mapOf(
                "location" to ToolProperty("string", "City/place name; include country to disambiguate."),
            ),
            required = listOf("location"),
        ),
    ),
)
