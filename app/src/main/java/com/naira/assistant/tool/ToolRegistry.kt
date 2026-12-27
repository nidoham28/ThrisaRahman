package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.presentation.terminal.tool.TerminalManagement
import com.naira.assistant.tool.builtin.AlarmManagement
import com.naira.assistant.tool.builtin.CalendarManagement
import com.naira.assistant.tool.builtin.CommunicateManagement
import com.naira.assistant.tool.builtin.DeviceManagement
import com.naira.assistant.tool.installed.LiveCricketReport
import com.naira.assistant.tool.installed.LiveWeatherReport
import com.naira.assistant.tool.builtin.MultimediaManagement
import com.naira.assistant.tool.builtin.NotesManagement
import com.naira.assistant.tool.builtin.PhoneControl
import com.naira.assistant.tool.builtin.RandomManagement
import com.naira.assistant.tool.builtin.ReminderManagement
import com.naira.assistant.tool.builtin.TodoManagement
import com.naira.assistant.tool.installed.WikipediaManagement
import com.naira.assistant.tool.util.ToolSearchEngine

/**
 * The app-wide catalog of [ToolManagement] classes.
 *
 * Registration only lists the classes; each class supplies its own name, description, schema,
 * policy flags and execution. All name-keyed metadata is derived from the registered classes.
 */
object ToolRegistry {

    @Volatile
    private var activeSearchEngine: ToolSearchEngine? = null

    val managementTools: List<ToolManagement> = listOf(
        NotesManagement,
        TodoManagement,
        CalendarManagement,
        AlarmManagement,
        ReminderManagement,
        DeviceManagement,
        PhoneControl,
        MultimediaManagement,
        CommunicateManagement,
        LiveCricketReport,
        WikipediaManagement,
        LiveWeatherReport,
        RandomManagement,
        TerminalManagement,
    ).also { registered ->
        val duplicateNames = registered.groupingBy(ToolManagement::name)
            .eachCount()
            .filterValues { it > 1 }
            .keys
        require(duplicateNames.isEmpty()) {
            "Tool names must be unique: ${duplicateNames.joinToString()}"
        }
        require(registered.all { it.name.isNotBlank() && it.description.isNotBlank() }) {
            "Every registered tool must have a name and a useful description."
        }
    }

    val definitions: List<ToolDefinition> = managementTools.map(ToolManagement::definition)

    val settingsPermissionRequiredNames: Set<String> =
        managementTools.filter(ToolManagement::settingsPermissionRequired)
            .map(ToolManagement::name)
            .toSet()

    val customPluginTools: Map<String, Set<String>> =
        managementTools.mapNotNull { tool -> tool.pluginId?.let { it to tool.name } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, names) -> names.toSet() }

    private val definitionsByName: Map<String, ToolDefinition> by lazy {
        definitions.associateBy { it.function.name }
    }

    private val managementByName: Map<String, ToolManagement> by lazy {
        managementTools.associateBy(ToolManagement::name)
    }

    /** The management class for [name], or null when no registered tool has that name. */
    fun management(name: String): ToolManagement? = managementByName[name]

    fun find(name: String): ToolDefinition? = definitionsByName[name]

    fun isParallelizable(name: String): Boolean = management(name)?.parallelizable == true

    fun customPluginForTool(name: String): String? = management(name)?.pluginId

    fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolDefinition> =
        managementTools
            .filter { tool -> tool.pluginId?.let(installedPluginIds::contains) ?: true }
            .map(ToolManagement::definition)

    fun search(
        query: String,
        topK: Int = 5,
    ): List<ToolDefinition> =
        (activeSearchEngine ?: synchronized(this) {
            activeSearchEngine ?: ToolSearchEngine(definitions).also { activeSearchEngine = it }
        }).search(query, topK)
}
