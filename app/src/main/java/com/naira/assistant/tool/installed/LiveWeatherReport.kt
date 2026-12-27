package com.naira.assistant.tool.installed

import com.naira.assistant.core.tools.executor.executeWeatherReport
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

const val LIVE_WEATHER_REPORT_TOOL_NAME = "live_weather_report"

@Serializable
data class LiveWeatherReportArgs(
    val location: String,
)

/** Current weather and 3-day forecast (Weather plugin). */
object LiveWeatherReport : ToolManagement() {

    override val name: String = LIVE_WEATHER_REPORT_TOOL_NAME

    override val description: String =
        "Returns current conditions, 12-hour details, and a 3-day forecast for a location. Use when the user asks for current weather or a near-term forecast for a place. A specific location is required (clarify ambiguous places), and a WeatherAPI key must be configured in Settings. Do not use for general climate or meteorology questions, and never guess current conditions."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "location" to ToolProperty("string", "City/place name; include country to disambiguate."),
        ),
        required = listOf("location"),
    )

    override val pluginId: String = "weather"

    override val parallelizable: Boolean = true

    override fun isAvailable(environment: ToolEnvironment): Boolean =
        environment.isPluginInstalled(pluginId) { storage, userId -> storage.getWeatherApiKey(userId) }

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult =
        ToolResults.fromJson(executeWeatherReport(args, environment.weatherApiKey))
}
