package com.naira.assistant.tool

import com.naira.assistant.core.tools.ToolSearchEngine
import com.naira.assistant.core.tools.definition.MemoryTools.insertMemoryTool
import com.naira.assistant.core.tools.definition.MemoryTools.listMemoriesTool
import com.naira.assistant.core.tools.definition.MemoryTools.mergeMemoriesTool
import com.naira.assistant.core.tools.definition.MemoryTools.removeMemoryTool
import com.naira.assistant.core.tools.definition.MemoryTools.searchMemoriesTool
import com.naira.assistant.core.tools.definition.MemoryTools.updateMemoryTool
import com.naira.assistant.core.tools.definition.bluetoothControlTool
import com.naira.assistant.core.tools.definition.captureScreenTool
import com.naira.assistant.core.tools.definition.checkAppInstalledTool
import com.naira.assistant.core.tools.definition.composeEmailTool
import com.naira.assistant.core.tools.definition.composeTextMessageTool
import com.naira.assistant.core.tools.definition.controlAudioPlaybackTool
import com.naira.assistant.core.tools.definition.createAlarmTool
import com.naira.assistant.core.tools.definition.createCalendarEventTool
import com.naira.assistant.core.tools.definition.createNoteTool
import com.naira.assistant.core.tools.definition.createReminderTool
import com.naira.assistant.core.tools.definition.createTodoTool
import com.naira.assistant.core.tools.definition.cricketMatchesTool
import com.naira.assistant.core.tools.definition.cricketScorecardTool
import com.naira.assistant.core.tools.definition.deleteAlarmTool
import com.naira.assistant.core.tools.definition.deleteCalendarEventTool
import com.naira.assistant.core.tools.definition.deleteNoteTool
import com.naira.assistant.core.tools.definition.deleteReminderTool
import com.naira.assistant.core.tools.definition.deleteTodoTool
import com.naira.assistant.core.tools.definition.deviceInfoTool
import com.naira.assistant.core.tools.definition.findEmailContactTool
import com.naira.assistant.core.tools.definition.findTerminalTool
import com.naira.assistant.core.tools.definition.flashlightControlTool
import com.naira.assistant.core.tools.definition.getAlarmTool
import com.naira.assistant.core.tools.definition.getCalendarEventTool
import com.naira.assistant.core.tools.definition.getMediaStatusTool
import com.naira.assistant.core.tools.definition.getWeatherReportTool
import com.naira.assistant.core.tools.definition.getYouTubeVideoInfoTool
import com.naira.assistant.core.tools.definition.listAlarmsTool
import com.naira.assistant.core.tools.definition.listCalendarEventsTool
import com.naira.assistant.core.tools.definition.listInstalledAppsTool
import com.naira.assistant.core.tools.definition.listNotesTool
import com.naira.assistant.core.tools.definition.listRemindersTool
import com.naira.assistant.core.tools.definition.listTodosTool
import com.naira.assistant.core.tools.definition.liveCricketScoresTool
import com.naira.assistant.core.tools.definition.markReminderDoneTool
import com.naira.assistant.core.tools.definition.markTodoDoneTool
import com.naira.assistant.core.tools.definition.markTodoUndoneTool
import com.naira.assistant.core.tools.definition.mediaPlaybackControlTool
import com.naira.assistant.core.tools.definition.mediaVolumeControlTool
import com.naira.assistant.core.tools.definition.nairaDeveloperInfoTool
import com.naira.assistant.core.tools.definition.openAppTool
import com.naira.assistant.core.tools.definition.performScreenActionTool
import com.naira.assistant.core.tools.definition.phoneAlertControlTool
import com.naira.assistant.core.tools.definition.playYouTubeAudioTool
import com.naira.assistant.core.tools.definition.playYouTubeVideoTool
import com.naira.assistant.core.tools.definition.randomBooleanTool
import com.naira.assistant.core.tools.definition.randomNumberTool
import com.naira.assistant.core.tools.definition.randomPictureTool
import com.naira.assistant.core.tools.definition.readScreenTextTool
import com.naira.assistant.core.tools.definition.readWikipediaArticleTool
import com.naira.assistant.core.tools.definition.searchNotesTool
import com.naira.assistant.core.tools.definition.searchRemindersTool
import com.naira.assistant.core.tools.definition.searchTodosTool
import com.naira.assistant.core.tools.definition.searchWikipediaTool
import com.naira.assistant.core.tools.definition.searchYouTubeTool
import com.naira.assistant.core.tools.definition.setTimerTool
import com.naira.assistant.core.tools.definition.shareTextTool
import com.naira.assistant.core.tools.definition.showAlarmsTool
import com.naira.assistant.core.tools.definition.showNotificationTool
import com.naira.assistant.core.tools.definition.showToastTool
import com.naira.assistant.core.tools.definition.snoozeReminderTool
import com.naira.assistant.core.tools.definition.terminalCalculationTool
import com.naira.assistant.core.tools.definition.timeTool
import com.naira.assistant.core.tools.definition.updateAlarmTool
import com.naira.assistant.core.tools.definition.updateCalendarEventTool
import com.naira.assistant.core.tools.definition.updateNoteTool
import com.naira.assistant.core.tools.definition.updateReminderTool
import com.naira.assistant.core.tools.definition.updateTodoTool
import com.naira.assistant.core.tools.definition.wifiControlTool
import com.naira.assistant.tool.builtin.createMemoryTool
import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolCall
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.callback.MemoryStore
import com.naira.assistant.util.JsonObject
import com.naira.assistant.util.JsonParser
import kotlinx.coroutines.CancellationException

/**
 * The set of tools offered to a model.
 *
 * Invocation is defensive: unknown tools, malformed arguments, and tool failures all come back as a
 * short error string so the model can recover instead of the whole turn aborting.
 *
 * `ToolRegistry()` is empty on purpose — use [ToolRegistry.default] to enable all built-in tools,
 * or [ToolRegistry.of] to pass a custom set.
 */
class ToolRegistry(tools: List<Tool> = emptyList()) {

    /** Every registered tool, deduplicated by name in registration order. */
    val available: List<Tool> = tools.distinctBy { it.name }

    private val byName: Map<String, Tool> = available.associateBy { it.name }

    /** True when no tool can be offered to the model. */
    val isEmpty: Boolean get() = available.isEmpty()

    /** Looks up a registered tool by [name], or `null` if absent. */
    operator fun get(name: String): Tool? = byName[name]

    /** Wire description of every tool. */
    fun specs(): List<ToolSpec> = available.map { tool ->
        ToolSpec(
            name = tool.name,
            description = tool.description,
            parameters = tool.parametersSchema,
        )
    }

    /** Runs [call] and always returns a string suitable for sending back to the model. */
    suspend fun invoke(call: ToolCall): String {
        val tool = byName[call.name] ?: run {
            val known = if (byName.isEmpty()) "none" else byName.keys.joinToString(", ")
            return "Error: unknown tool '${call.name}'. Available: $known."
        }

        val arguments = if (call.arguments.isBlank()) {
            JsonObject(emptyMap())
        } else {
            JsonParser.parseOrNull(call.arguments)
                ?: return "Error: arguments for '${call.name}' are not valid JSON."
        }

        return try {
            tool.invoke(arguments)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            "Error: '${call.name}' failed: ${error.message ?: error::class.simpleName}"
        }
    }

    companion object {
        @Volatile
        private var activeSearchEngine: ToolSearchEngine? = null

        /** Builds a registry from [tools], ignoring duplicates so registration order wins. */
        fun of(vararg tools: Tool): ToolRegistry = ToolRegistry(tools.toList())

        /** Central registry containing all built-in assistant tools. */
        fun default(
            memoryStore: MemoryStore,
        ): ToolRegistry = of(
            createMemoryTool(memoryStore),
            // নতুন কোনো টুল বানালে শুধু এখানে যোগ করবেন
        )

        val customPluginTools: Map<String, Set<String>> = mapOf(
            "weather" to setOf("get_weather_report"),
            "cricket" to setOf(
                "get_live_cricket_scores",
                "get_cricket_matches",
                "get_cricket_scorecard",
            ),
        )

        val settingsPermissionRequiredNames = setOf(
            "insert_memory",
            "update_memory",
            "remove_memory",
            "merge_memories",
            "update_note",
            "delete_note",
            "update_calendar_event",
            "delete_calendar_event",
            "update_todo",
            "delete_todo",
            "update_alarm",
            "delete_alarm",
            "update_reminder",
            "delete_reminder",
            "capture_screen",
            "read_screen_text",
            "perform_screen_action",
            "get_device_info",
            "control_flashlight",
            "control_bluetooth",
            "control_wifi",
            "list_installed_apps",
            "check_app_installed",
            "open_app",
            "phone_alert_control",
            "media_playback_control",
            "media_volume_control",
            "get_media_status",
            "compose_email",
            "compose_text_message",
            "share_text",
            "find_email_contact",
            "get_live_cricket_scores",
            "get_cricket_matches",
            "get_cricket_scorecard",
            "terminal_find_tool",
            "terminal_calculate",
            "random_picture",
            "show_notification",
        )

        val definitions: List<ToolSpec> = listOf(
            insertMemoryTool(),
            updateMemoryTool(),
            removeMemoryTool(),
            mergeMemoriesTool(),
            searchMemoriesTool(),
            listMemoriesTool(),
            createNoteTool(),
            updateNoteTool(),
            deleteNoteTool(),
            listNotesTool(),
            searchNotesTool(),
            createCalendarEventTool(),
            listCalendarEventsTool(),
            getCalendarEventTool(),
            updateCalendarEventTool(),
            deleteCalendarEventTool(),
            createTodoTool(),
            updateTodoTool(),
            deleteTodoTool(),
            listTodosTool(),
            searchTodosTool(),
            markTodoDoneTool(),
            markTodoUndoneTool(),
            createAlarmTool(),
            listAlarmsTool(),
            getAlarmTool(),
            updateAlarmTool(),
            deleteAlarmTool(),
            setTimerTool(),
            showAlarmsTool(),
            createReminderTool(),
            updateReminderTool(),
            deleteReminderTool(),
            listRemindersTool(),
            searchRemindersTool(),
            snoozeReminderTool(),
            markReminderDoneTool(),
            captureScreenTool(),
            readScreenTextTool(),
            performScreenActionTool(),
            timeTool(),
            deviceInfoTool(),
            flashlightControlTool(),
            bluetoothControlTool(),
            wifiControlTool(),
            listInstalledAppsTool(),
            checkAppInstalledTool(),
            openAppTool(),
            mediaPlaybackControlTool(),
            mediaVolumeControlTool(),
            getMediaStatusTool(),
            phoneAlertControlTool(),
            searchYouTubeTool(),
            searchWikipediaTool(),
            readWikipediaArticleTool(),
            getYouTubeVideoInfoTool(),
            playYouTubeAudioTool(),
            playYouTubeVideoTool(),
            controlAudioPlaybackTool(),
            composeEmailTool(),
            composeTextMessageTool(),
            shareTextTool(),
            findEmailContactTool(),
            liveCricketScoresTool(),
            cricketMatchesTool(),
            cricketScorecardTool(),
            findTerminalTool(),
            terminalCalculationTool(),
            nairaDeveloperInfoTool(),
            getWeatherReportTool(),
            randomNumberTool(),
            randomBooleanTool(),
            randomPictureTool(),
            showToastTool(),
            showNotificationTool(),
        ).also { registered ->
            val duplicateNames = registered.groupingBy(ToolSpec::name)
                .eachCount()
                .filterValues { it > 1 }
                .keys
            require(duplicateNames.isEmpty()) {
                "Tool names must be unique: ${duplicateNames.joinToString()}"
            }
            require(registered.all { it.name.isNotBlank() && it.description.isNotBlank() }) {
                "Every registered tool must have a name and a useful description."
            }
            check(settingsPermissionRequiredNames.all { required ->
                registered.any { it.name == required }
            }) {
                "A settings-permission tool is missing from the registry."
            }
        }

        private val definitionsByName: Map<String, ToolSpec> by lazy {
            definitions.associateBy(ToolSpec::name)
        }

        fun find(name: String): ToolSpec? = definitionsByName[name]

        fun isParallelizable(name: String): Boolean = name in parallelizableToolNames

        fun customPluginForTool(name: String): String? =
            customPluginTools.entries.firstOrNull { name in it.value }?.key

        fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolSpec> =
            definitions.filter { spec ->
                customPluginForTool(spec.name)?.let(installedPluginIds::contains) ?: true
            }

        fun search(
            query: String,
            topK: Int = 5,
        ): List<ToolSpec> =
            (activeSearchEngine ?: synchronized(this) {
                activeSearchEngine ?: ToolSearchEngine(definitions).also { activeSearchEngine = it }
            }).search(query, topK)

        private val parallelizableToolNames = setOf(
            "get_alarm",
            "list_alarms",
            "list_installed_apps",
            "check_app_installed",
            "list_calendar_events",
            "get_calendar_event",
            "get_live_cricket_scores",
            "get_cricket_matches",
            "get_cricket_scorecard",
            "get_current_time",
            "get_device_info",
            "search_memories",
            "list_memories",
            "search_youtube",
            "list_notes",
            "search_notes",
            "list_reminders",
            "search_reminders",
            "random_number",
            "random_boolean",
            "list_todos",
            "search_todos",
            "get_weather_report",
        )
    }
}