package com.naira.assistant.tool.provider

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolProvider
import com.naira.assistant.presentation.terminal.tool.TERMINAL_MANAGEMENT_TOOL_NAME
import com.naira.assistant.presentation.terminal.tool.terminalManagementToolDefinition
import com.naira.assistant.tool.builtin.ALARM_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.CALENDAR_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.COMMUNICATE_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.DEVICE_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.LIVE_CRICKET_REPORT_TOOL_NAME
import com.naira.assistant.tool.builtin.LIVE_WEATHER_REPORT_TOOL_NAME
import com.naira.assistant.tool.builtin.MULTIMEDIA_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.NAIRA_INFORMATION_TOOL_NAME
import com.naira.assistant.tool.builtin.NOTES_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.PHONE_CONTROL_TOOL_NAME
import com.naira.assistant.tool.builtin.RANDOM_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.REMINDER_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.TODO_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.WIKIPEDIA_MANAGEMENT_TOOL_NAME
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
import kotlinx.serialization.json.JsonObject

/**
 * Shared execution backed provider for one tool category.
 *
 * Each subclass exposes one category's [ToolDefinition] declarations and routes raw arguments to
 * the shared app executor.
 */
abstract class BuiltInToolProvider(
    private val executeRaw: suspend (name: String, arguments: String) -> ToolExecutionResult,
) : ToolProvider {
    override fun definitions(): List<ToolDefinition> = toolDefinitions()

    override fun handles(name: String): Boolean =
        toolDefinitions().any { it.function.name == name }

    override suspend fun executeOneShotResult(name: String, arguments: String): ToolExecutionResult =
        executeRaw(name, arguments)

    protected abstract fun toolDefinitions(): List<ToolDefinition>
}

class NotesManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(notesManagementToolDefinition())
    override fun handles(name: String) = name == NOTES_MANAGEMENT_TOOL_NAME
}

class TodoManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(todoManagementToolDefinition())
    override fun handles(name: String) = name == TODO_MANAGEMENT_TOOL_NAME
}

class CalendarManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(calendarManagementToolDefinition())
    override fun handles(name: String) = name == CALENDAR_MANAGEMENT_TOOL_NAME
}

class AlarmManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(alarmManagementToolDefinition())
    override fun handles(name: String) = name == ALARM_MANAGEMENT_TOOL_NAME
}

class ReminderManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(reminderManagementToolDefinition())
    override fun handles(name: String) = name == REMINDER_MANAGEMENT_TOOL_NAME
}

class DeviceManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(deviceManagementToolDefinition())
    override fun handles(name: String) = name == DEVICE_MANAGEMENT_TOOL_NAME
}

class PhoneControlToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(phoneControlToolDefinition())
    override fun handles(name: String) = name == PHONE_CONTROL_TOOL_NAME
}

class MultimediaManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(multimediaManagementToolDefinition())
    override fun handles(name: String) = name == MULTIMEDIA_MANAGEMENT_TOOL_NAME
}

class CommunicateManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(communicateManagementToolDefinition())
    override fun handles(name: String) = name == COMMUNICATE_MANAGEMENT_TOOL_NAME
}

class LiveCricketReportToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(liveCricketReportToolDefinition())
    override fun handles(name: String) = name == LIVE_CRICKET_REPORT_TOOL_NAME
}

class NairaInformationToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(nairaInformationToolDefinition())
    override fun handles(name: String) = name == NAIRA_INFORMATION_TOOL_NAME
}

class WikipediaManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(wikipediaManagementToolDefinition())
    override fun handles(name: String) = name == WIKIPEDIA_MANAGEMENT_TOOL_NAME
}

class LiveWeatherReportToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(liveWeatherReportToolDefinition())
    override fun handles(name: String) = name == LIVE_WEATHER_REPORT_TOOL_NAME
}

class RandomManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(randomManagementToolDefinition())
    override fun handles(name: String) = name == RANDOM_MANAGEMENT_TOOL_NAME
}

class TerminalManagementToolProvider(executeRaw: suspend (String, String) -> ToolExecutionResult) :
    BuiltInToolProvider(executeRaw) {
    override fun toolDefinitions() = listOf(terminalManagementToolDefinition())
    override fun handles(name: String) = name == TERMINAL_MANAGEMENT_TOOL_NAME
}

/** All built-in providers backed by one shared raw executor. */
fun builtInToolProviders(
    executeRaw: suspend (name: String, arguments: String) -> ToolExecutionResult,
): List<ToolProvider> = listOf(
    NotesManagementToolProvider(executeRaw),
    TodoManagementToolProvider(executeRaw),
    CalendarManagementToolProvider(executeRaw),
    AlarmManagementToolProvider(executeRaw),
    ReminderManagementToolProvider(executeRaw),
    DeviceManagementToolProvider(executeRaw),
    PhoneControlToolProvider(executeRaw),
    MultimediaManagementToolProvider(executeRaw),
    CommunicateManagementToolProvider(executeRaw),
    LiveCricketReportToolProvider(executeRaw),
    NairaInformationToolProvider(executeRaw),
    WikipediaManagementToolProvider(executeRaw),
    LiveWeatherReportToolProvider(executeRaw),
    RandomManagementToolProvider(executeRaw),
    TerminalManagementToolProvider(executeRaw),
)
