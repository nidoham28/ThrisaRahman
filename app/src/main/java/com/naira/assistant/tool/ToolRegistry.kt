package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.tool.builtin.alarmManagementToolDefinition
import com.naira.assistant.tool.builtin.calendarManagementToolDefinition
import com.naira.assistant.tool.builtin.communicateManagementToolDefinition
import com.naira.assistant.tool.builtin.deviceManagementToolDefinition
import com.naira.assistant.tool.builtin.liveCricketReportToolDefinition
import com.naira.assistant.tool.builtin.liveWeatherReportToolDefinition
import com.naira.assistant.tool.builtin.multimediaManagementToolDefinition
import com.naira.assistant.tool.builtin.nairaInformationToolDefinition
import com.naira.assistant.tool.builtin.notesManagementToolDefinition
import com.naira.assistant.tool.builtin.phoneControlToolDefinition
import com.naira.assistant.tool.builtin.randomManagementToolDefinition
import com.naira.assistant.tool.builtin.reminderManagementToolDefinition
import com.naira.assistant.tool.builtin.todoManagementToolDefinition
import com.naira.assistant.tool.builtin.wikipediaManagementToolDefinition
import com.naira.assistant.presentation.terminal.tool.terminalManagementToolDefinition
import com.naira.assistant.tool.util.ToolSearchEngine

/** The app-wide catalog of tool definitions. */
object ToolRegistry {

    @Volatile
    private var activeSearchEngine: ToolSearchEngine? = null

    val customPluginTools: Map<String, Set<String>> = mapOf(
        "weather" to setOf("live_weather_report"),
        "cricket" to setOf("live_cricket_report"),
    )

    val settingsPermissionRequiredNames = setOf(
        "notes_management",
        "todo_management",
        "calendar_management",
        "alarm_management",
        "reminder_management",
        "device_management",
        "phone_control",
        "communicate_management",
        "terminal_management",
    )

    val definitions: List<ToolDefinition> = listOf(
        notesManagementToolDefinition(),
        todoManagementToolDefinition(),
        calendarManagementToolDefinition(),
        alarmManagementToolDefinition(),
        reminderManagementToolDefinition(),
        deviceManagementToolDefinition(),
        phoneControlToolDefinition(),
        multimediaManagementToolDefinition(),
        communicateManagementToolDefinition(),
        liveCricketReportToolDefinition(),
        nairaInformationToolDefinition(),
        wikipediaManagementToolDefinition(),
        liveWeatherReportToolDefinition(),
        randomManagementToolDefinition(),
        terminalManagementToolDefinition(),
    ).also { registered ->
        val duplicateNames = registered.groupingBy { it.function.name }
            .eachCount()
            .filterValues { it > 1 }
            .keys
        require(duplicateNames.isEmpty()) {
            "Tool names must be unique: ${duplicateNames.joinToString()}"
        }
        require(registered.all { it.function.name.isNotBlank() && it.function.description.isNotBlank() }) {
            "Every registered tool must have a name and a useful description."
        }
        check(settingsPermissionRequiredNames.all { required ->
            registered.any { it.function.name == required }
        }) {
            "A settings-permission tool is missing from the registry."
        }
    }

    private val definitionsByName: Map<String, ToolDefinition> by lazy {
        definitions.associateBy { it.function.name }
    }

    fun find(name: String): ToolDefinition? = definitionsByName[name]

    fun isParallelizable(name: String): Boolean = name in parallelizableToolNames

    fun customPluginForTool(name: String): String? =
        customPluginTools.entries.firstOrNull { name in it.value }?.key

    fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolDefinition> =
        definitions.filter { tool ->
            customPluginForTool(tool.function.name)?.let(installedPluginIds::contains) ?: true
        }

    fun search(
        query: String,
        topK: Int = 5,
    ): List<ToolDefinition> =
        (activeSearchEngine ?: synchronized(this) {
            activeSearchEngine ?: ToolSearchEngine(definitions).also { activeSearchEngine = it }
        }).search(query, topK)

    private val parallelizableToolNames = setOf(
        "live_cricket_report",
        "live_weather_report",
    )
}
