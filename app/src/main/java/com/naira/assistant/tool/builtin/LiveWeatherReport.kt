package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.definition.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val LIVE_WEATHER_REPORT_TOOL_NAME = "live_weather_report"

fun liveWeatherReportToolSpec(): ToolSpec = toolSpec(
    name = LIVE_WEATHER_REPORT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Returns current conditions, 12-hour details, and a 3-day forecast for a location.",
        trigger = "The user asks for current weather or a near-term forecast for a place.",
        notFor = "Do not use for general climate or meteorology questions; never guess current conditions.",
        prerequisite = "A specific `location` is required; clarify ambiguous places. A WeatherAPI key must be configured in Settings.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("location") {
                put("type", "string")
                put("description", "City/place name; include country to disambiguate.")
                put("minLength", 1)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("location")) }
    },
)
