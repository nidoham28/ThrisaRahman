package com.naira.assistant.tool.installed

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Live cricket scores, fixtures and scorecards as independent tools (Cricket plugin). */
object LiveCricketReport : ToolManagement() {

    private fun available(environment: ToolEnvironment): Boolean =
        environment.isPluginInstalled("cricket") { storage, userId -> storage.getCricApiKey(userId) }

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "get_live_cricket_scores",
            description = "Fetches currently live cricket match scores from the configured cricket service. Use when the user asks for live cricket scores or what is happening in a match right now. The Cricket plugin must be installed.",
            parameters = ToolParameters(),
            pluginId = "cricket",
            parallelizable = true,
            isAvailable = { environment -> available(environment) },
            execute = { _, environment ->
                ToolResults.fromJson(environment.cricketClient.getLiveScores())
            },
        ),
        managedTool(
            name = "get_cricket_matches",
            description = "Fetches recent and upcoming cricket match listings with optional offset. Use when the user asks for cricket fixtures, match results, or match IDs. The Cricket plugin must be installed.",
            parameters = ToolParameters(
                properties = mapOf("offset" to ToolProperty("integer", "Zero-based match-list offset; defaults to 0.")),
            ),
            pluginId = "cricket",
            parallelizable = true,
            isAvailable = { environment -> available(environment) },
            execute = { args, environment ->
                ToolResults.fromJson(environment.cricketClient.getMatches(args))
            },
        ),
        managedTool(
            name = "get_cricket_scorecard",
            description = "Fetches the detailed scorecard for one cricket match. Use when the user asks for a specific match scorecard. Provide the exact match_id returned by a match listing. The Cricket plugin must be installed.",
            parameters = ToolParameters(
                properties = mapOf("match_id" to ToolProperty("string", "Exact CricAPI match ID from a live-score or match-list result.")),
                required = listOf("match_id"),
            ),
            pluginId = "cricket",
            parallelizable = true,
            isAvailable = { environment -> available(environment) },
            execute = { args, environment ->
                ToolResults.fromJson(environment.cricketClient.getScorecard(args))
            },
        ),
    )
}
