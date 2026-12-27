package com.naira.assistant.tool.installed

import com.naira.assistant.core.tools.executor.executeWeatherReport
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Current weather and 3-day forecast (Weather plugin). */
object LiveWeatherReport : ToolManagement() {

    private fun available(environment: ToolEnvironment): Boolean =
        environment.isPluginInstalled("weather") { storage, userId -> storage.getWeatherApiKey(userId) }

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "live_weather_report",
            description = "Returns current conditions, 12-hour details, and a 3-day forecast for a location. Use when the user asks for current weather or a near-term forecast for a place. A specific location is required and a WeatherAPI key must be configured in Settings. Never guess current conditions.",
            parameters = ToolParameters(
                properties = mapOf(
                    "location" to ToolProperty("string", "City/place name; include country to disambiguate."),
                ),
                required = listOf("location"),
            ),
            pluginId = "weather",
            parallelizable = true,
            isAvailable = { environment -> available(environment) },
            execute = { args, environment ->
                ToolResults.fromJson(executeWeatherReport(args, environment.weatherApiKey))
            },
        ),
    )
}
