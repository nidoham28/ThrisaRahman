package com.naira.assistant.tool

import com.naira.assistant.tool.util.ToolSearchEngine
import com.naira.assistant.tool.builtin.memoryManagementToolBlueprint
import com.naira.assistant.tool.builtin.notesManagementToolBlueprint
import com.naira.assistant.tool.builtin.todoManagementToolBlueprint
import com.naira.assistant.tool.builtin.calendarManagementToolBlueprint
import com.naira.assistant.tool.builtin.alarmManagementToolBlueprint
import com.naira.assistant.tool.builtin.reminderManagementToolBlueprint
import com.naira.assistant.tool.builtin.deviceManagementToolBlueprint
import com.naira.assistant.tool.builtin.phoneControlToolBlueprint
import com.naira.assistant.tool.builtin.multimediaManagementToolBlueprint
import com.naira.assistant.tool.builtin.liveCricketReportToolBlueprint
import com.naira.assistant.tool.builtin.liveWeatherReportToolBlueprint
import com.naira.assistant.tool.builtin.randomManagementToolBlueprint
import com.naira.assistant.tool.builtin.communicateManagementToolBlueprint
import com.naira.assistant.tool.builtin.nairaInformationToolBlueprint
import com.naira.assistant.tool.builtin.wikipediaManagementToolBlueprint
import com.naira.assistant.tool.builtin.termuxCommandToolBlueprint
import com.naira.assistant.tool.builtin.webBrowserToolBlueprint
import com.naira.assistant.tool.domain.ToolBlueprint

/** The app-wide catalog of class-based Koog tool definitions. */
object ToolRegistry {

    @Volatile
    private var activeSearchEngine: ToolSearchEngine? = null

    val customPluginTools: Map<String, Set<String>> = mapOf(
        "weather" to setOf("live_weather_report"),
        "cricket" to setOf("live_cricket_report"),
    )

    val settingsPermissionRequiredNames = setOf(
        "memory_management",
        "notes_management",
        "todo_management",
        "calendar_management",
        "alarm_management",
        "reminder_management",
        "device_management",
        "phone_control",
        "communicate_management",
    )

    val definitions: List<ToolBlueprint> = listOf(
        memoryManagementToolBlueprint(),
        notesManagementToolBlueprint(),
        todoManagementToolBlueprint(),
        calendarManagementToolBlueprint(),
        alarmManagementToolBlueprint(),
        reminderManagementToolBlueprint(),
        deviceManagementToolBlueprint(),
        phoneControlToolBlueprint(),
        multimediaManagementToolBlueprint(),
        communicateManagementToolBlueprint(),
        liveCricketReportToolBlueprint(),
        nairaInformationToolBlueprint(),
        wikipediaManagementToolBlueprint(),
        liveWeatherReportToolBlueprint(),
        randomManagementToolBlueprint(),
        termuxCommandToolBlueprint(),
        webBrowserToolBlueprint(),
    ).also { registered ->
        val duplicateNames = registered.groupingBy(ToolBlueprint::name)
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

    private val definitionsByName: Map<String, ToolBlueprint> by lazy {
        definitions.associateBy(ToolBlueprint::name)
    }

    fun find(name: String): ToolBlueprint? = definitionsByName[name]

    fun isParallelizable(name: String): Boolean = name in parallelizableToolNames

    fun customPluginForTool(name: String): String? =
        customPluginTools.entries.firstOrNull { name in it.value }?.key

    fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolBlueprint> =
        definitions.filter { spec ->
            customPluginForTool(spec.name)?.let(installedPluginIds::contains) ?: true
        }

    fun search(
        query: String,
        topK: Int = 5,
    ): List<ToolBlueprint> =
        (activeSearchEngine ?: synchronized(this) {
            activeSearchEngine ?: ToolSearchEngine(definitions).also { activeSearchEngine = it }
        }).search(query, topK)

    private val parallelizableToolNames = setOf(
        "live_cricket_report",
        "live_weather_report",
    )
}
