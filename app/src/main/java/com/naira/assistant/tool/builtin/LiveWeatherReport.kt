package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.Serializable

const val LIVE_WEATHER_REPORT_TOOL_NAME = "live_weather_report"

@Serializable
data class LiveWeatherReportArgs(
    @property:LLMDescription("City/place name; include country to disambiguate.")
    val location: String,
)

fun liveWeatherReportToolBlueprint(): ToolBlueprint = toolBlueprint<LiveWeatherReportArgs>(
    name = LIVE_WEATHER_REPORT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Returns current conditions, 12-hour details, and a 3-day forecast for a location.",
        trigger = "The user asks for current weather or a near-term forecast for a place.",
        notFor = "Do not use for general climate or meteorology questions; never guess current conditions.",
        prerequisite = "A specific `location` is required; clarify ambiguous places. A WeatherAPI key must be configured in Settings.",
    ),
    parallelizable = true,
)
