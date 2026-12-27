package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    @property:LLMDescription("Cricket information to retrieve.")
    val action: CricketReportAction,
    @property:LLMDescription("Zero-based match-list offset; defaults to 0.")
    val offset: Int? = null,
    @property:LLMDescription("Exact CricAPI match ID from a live-score or match-list result.")
    val match_id: String? = null,
)

fun liveCricketReportToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = LIVE_CRICKET_REPORT_TOOL_NAME,
        description = """
            - **Purpose:** Fetches live cricket scores, match listings, and detailed scorecards from the configured cricket service.
            - **Mandatory trigger:** The user asks for live cricket scores, fixtures, match results, or a specific match scorecard.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** This integration provides scores and match data, not a general cricket news feed. Do not invent details absent from the returned data.
            - **Prerequisites:** Set `action` to the requested cricket operation. The Cricket plugin must be installed; scorecards require the exact `match_id` returned by a match listing.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Cricket information to retrieve. One of: get_live_cricket_scores, get_cricket_matches, get_cricket_scorecard."),
                "offset" to ToolProperty("integer", "Zero-based match-list offset; defaults to 0."),
                "match_id" to ToolProperty("string", "Exact CricAPI match ID from a live-score or match-list result."),
            ),
            required = listOf("action"),
        ),
    ),
)
