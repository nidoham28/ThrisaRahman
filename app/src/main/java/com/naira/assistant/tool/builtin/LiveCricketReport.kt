package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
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

fun liveCricketReportToolBlueprint(): ToolBlueprint = toolBlueprint<LiveCricketReportArgs>(
    name = LIVE_CRICKET_REPORT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Fetches live cricket scores, match listings, and detailed scorecards from the configured cricket service.",
        trigger = "The user asks for live cricket scores, fixtures, match results, or a specific match scorecard.",
        notFor = "This integration provides scores and match data, not a general cricket news feed. Do not invent details absent from the returned data.",
        prerequisite = "Set `action` to the requested cricket operation. The Cricket plugin must be installed; scorecards require the exact `match_id` returned by a match listing.",
    ),
    parallelizable = true,
)
