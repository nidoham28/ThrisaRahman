package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.presentation.memories.MemoryManagement
import com.naira.assistant.presentation.skills.SkillManagement
import com.naira.assistant.presentation.terminal.tool.TerminalManagement
import com.naira.assistant.tool.builtin.AlarmManagement
import com.naira.assistant.tool.builtin.CalendarManagement
import com.naira.assistant.tool.builtin.CommunicateManagement
import com.naira.assistant.tool.builtin.DeviceManagement
import com.naira.assistant.tool.builtin.MultimediaManagement
import com.naira.assistant.tool.builtin.NairaInformation
import com.naira.assistant.tool.builtin.NotesManagement
import com.naira.assistant.tool.builtin.PhoneControl
import com.naira.assistant.tool.builtin.RandomManagement
import com.naira.assistant.tool.builtin.ReminderManagement
import com.naira.assistant.tool.builtin.TodoManagement
import com.naira.assistant.tool.installed.LiveCricketReport
import com.naira.assistant.tool.installed.LiveWeatherReport
import com.naira.assistant.tool.installed.WikipediaManagement
import com.naira.assistant.tool.util.ToolSearchEngine

/**
 * The app-wide catalog of [ToolManagement] providers.
 *
 * Registration lists provider classes only. Each provider declares independent [ManagedTool]s
 * and every name-keyed lookup, definition and policy flag is derived from those tools.
 */
object ToolRegistry {

    @Volatile
    private var activeSearchEngine: ToolSearchEngine? = null

    val providers: List<ToolManagement> = listOf(
        NotesManagement,
        TodoManagement,
        CalendarManagement,
        AlarmManagement,
        ReminderManagement,
        MemoryManagement,
        DeviceManagement,
        PhoneControl,
        MultimediaManagement,
        CommunicateManagement,
        NairaInformation,
        LiveCricketReport,
        WikipediaManagement,
        LiveWeatherReport,
        RandomManagement,
        SkillManagement,
        TerminalManagement,
    )

    /** Every independent tool across all providers. */
    val tools: List<ManagedTool> = providers
        .flatMap(ToolManagement::tools)
        .also { allTools ->
            val duplicateNames = allTools.groupingBy(ManagedTool::name)
                .eachCount()
                .filterValues { it > 1 }
                .keys
            require(duplicateNames.isEmpty()) {
                "Tool names must be unique: ${duplicateNames.joinToString()}"
            }
            require(allTools.all { it.name.isNotBlank() && it.description.isNotBlank() }) {
                "Every registered tool must have a name and a useful description."
            }
        }

    val definitions: List<ToolDefinition> = tools.map(ManagedTool::definition)

    val settingsPermissionRequiredNames: Set<String> =
        tools.filter(ManagedTool::settingsPermissionRequired)
            .map(ManagedTool::name)
            .toSet()

    val customPluginTools: Map<String, Set<String>> =
        tools.mapNotNull { tool -> tool.pluginId?.let { it to tool.name } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, names) -> names.toSet() }

    private val definitionsByName: Map<String, ToolDefinition> by lazy {
        definitions.associateBy { it.function.name }
    }

    private val toolsByName: Map<String, ManagedTool> by lazy {
        tools.associateBy(ManagedTool::name)
    }

    /** The registered independent tool for [name], or null when no provider owns that name. */
    fun tool(name: String): ManagedTool? = toolsByName[name]

    /** The provider that owns [name], or null when no provider has that tool. */
    fun providerFor(name: String): ToolManagement? = providers.firstOrNull { it.handles(name) }

    fun find(name: String): ToolDefinition? = definitionsByName[name]

    fun isParallelizable(name: String): Boolean = tool(name)?.parallelizable == true

    fun customPluginForTool(name: String): String? = tool(name)?.pluginId

    fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolDefinition> =
        tools
            .filter { tool -> tool.pluginId?.let(installedPluginIds::contains) ?: true }
            .map(ManagedTool::definition)

    fun search(
        query: String,
        topK: Int = 5,
    ): List<ToolDefinition> =
        (activeSearchEngine ?: synchronized(this) {
            activeSearchEngine ?: ToolSearchEngine(definitions).also { activeSearchEngine = it }
        }).search(query, topK)
}
