package com.naira.assistant.tool.installed

import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

const val LIVE_CRICKET_REPORT_TOOL_NAME = "live_cricket_report"

@Suppress("EnumEntryName")
@Serializable
enum class CricketReportAction {
    @SerialName("get_live_cricket_scores") get_live_cricket_scores,
    @SerialName("get_cricket_matches") get_cricket_matches,
    @SerialName("get_cricket_scorecard") get_cricket_scorecard,
}

@Serializable
data class LiveCricketReportArgs(
    val action: CricketReportAction,
    val offset: Int? = null,
    val match_id: String? = null,
)

/** Live cricket scores, fixtures and scorecards (Cricket plugin). */
object LiveCricketReport : ToolManagement() {

    override val name: String = LIVE_CRICKET_REPORT_TOOL_NAME

    override val description: String =
        "Fetches live cricket scores, match listings, and detailed scorecards from the configured cricket service. Use when the user asks for live cricket scores, fixtures, match results, or a specific match scorecard. Set action to the requested cricket operation; the Cricket plugin must be installed, and scorecards require the exact match_id returned by a match listing. This provides scores and match data, not a general cricket news feed; do not invent details absent from the returned data."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Cricket information to retrieve. One of: get_live_cricket_scores, get_cricket_matches, get_cricket_scorecard."),
            "offset" to ToolProperty("integer", "Zero-based match-list offset; defaults to 0."),
            "match_id" to ToolProperty("string", "Exact CricAPI match ID from a live-score or match-list result."),
        ),
        required = listOf("action"),
    )

    override val pluginId: String = "cricket"

    override val parallelizable: Boolean = true

    override fun isAvailable(environment: ToolEnvironment): Boolean =
        environment.isPluginInstalled(pluginId) { storage, userId -> storage.getCricApiKey(userId) }

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid cricket information action is required.")
                },
            )
        val actionArgs = ToolJson.actionArgs(args)
        val cricket = environment.cricketClient
        val response = when (action) {
            "get_live_cricket_scores" -> cricket.getLiveScores()
            "get_cricket_matches" -> cricket.getMatches(actionArgs)
            "get_cricket_scorecard" -> cricket.getScorecard(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown cricket information action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }
}
