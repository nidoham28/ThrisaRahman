package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.definition.universalToolDescription
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toolSpec
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val LIVE_CRICKET_REPORT_TOOL_NAME = "live_cricket_report"

fun liveCricketReportToolSpec(): ToolSpec = toolSpec(
    name = LIVE_CRICKET_REPORT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Fetches live cricket scores, match listings, and detailed scorecards from the configured cricket service.",
        trigger = "The user asks for live cricket scores, fixtures, match results, or a specific match scorecard.",
        notFor = "This integration provides scores and match data, not a general cricket news feed. Do not invent details absent from the returned data.",
        prerequisite = "Set `action` to the requested cricket operation. The Cricket plugin must be installed; scorecards require the exact `match_id` returned by a match listing.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Cricket information to retrieve.")
                putJsonArray("enum") {
                    add("get_live_cricket_scores")
                    add("get_cricket_matches")
                    add("get_cricket_scorecard")
                }
            }
            putJsonObject("offset") {
                put("type", "integer")
                put("description", "Zero-based match-list offset; defaults to 0.")
                put("minimum", 0)
            }
            putJsonObject("match_id") {
                put("type", "string")
                put("description", "Exact CricAPI match ID from a live-score or match-list result.")
                put("minLength", 1)
            }
        }
        putJsonArray("required") { add(JsonPrimitive("action")) }
        put("additionalProperties", false)
    },
)
