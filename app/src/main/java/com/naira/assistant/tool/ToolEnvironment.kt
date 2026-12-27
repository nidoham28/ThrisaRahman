package com.naira.assistant.tool

import android.content.Context
import com.naira.assistant.ai.memory.SqliteMemoryStorage
import com.naira.assistant.core.database.alarm.SqliteAlarmDatabase
import com.naira.assistant.core.database.note.SqliteNoteDatabase
import com.naira.assistant.core.database.todo.SqliteTodoDatabase
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.sync.SupabaseReminderRepository
import com.naira.assistant.core.tools.executor.CricketToolExecutor
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.EmailContactStorage
import com.naira.assistant.tool.database.AndroidAlarmStore
import com.naira.assistant.tool.database.AndroidCalendarStore
import com.naira.assistant.tool.database.RepositoryReminderStore
import com.naira.assistant.tool.database.SqliteNotesStore
import com.naira.assistant.tool.database.SqliteTodoStore
import com.naira.assistant.tool.domain.callback.AlarmStore
import com.naira.assistant.tool.domain.callback.CalendarStore
import com.naira.assistant.tool.domain.callback.NotesStore
import com.naira.assistant.tool.domain.callback.ReminderStore
import com.naira.assistant.tool.domain.callback.TodoStore

/**
 * Application-scoped dependencies shared by every [ManagedTool] execution.
 *
 * Everything is created lazily from the application context, so constructing a manager stays
 * cheap and an unused database or plugin client is never opened. The stores themselves guard
 * their own persistence; this class only owns the single instance per process.
 */
class ToolEnvironment(context: Context) {
    val appContext: Context = context.applicationContext

    private val apiKeyStorage by lazy { ApiKeyStorage(appContext) }
    private val authService by lazy { SupabaseAuthService(appContext) }
    private val emailContactStorage by lazy { EmailContactStorage(appContext) }

    val notesStore: NotesStore by lazy {
        SqliteNotesStore(SqliteNoteDatabase.getInstance(appContext))
    }

    val todoStore: TodoStore by lazy {
        SqliteTodoStore(SqliteTodoDatabase.getInstance(appContext))
    }

    val calendarStore: CalendarStore by lazy {
        AndroidCalendarStore(appContext)
    }

    val alarmStore: AlarmStore by lazy {
        AndroidAlarmStore(appContext, SqliteAlarmDatabase.getInstance(appContext))
    }

    val reminderStore: ReminderStore by lazy {
        RepositoryReminderStore(SupabaseReminderRepository.getInstance())
    }

    val cricketClient: CricketToolExecutor by lazy {
        CricketToolExecutor(appContext)
    }

    val memoryStorage: SqliteMemoryStorage by lazy {
        SqliteMemoryStorage.getInstance(appContext)
    }

    val emailContacts: EmailContactStorage get() = emailContactStorage

    val currentUserId: String? get() = authService.currentUser()?.uid

    /** The long-term memory namespace for the signed-in user, or the shared device scope. */
    val memoryNamespace: String
        get() = SqliteMemoryStorage.namespaceFor(currentUserId)

    /** The signed-in user's WeatherAPI key, or an empty string before one is configured. */
    val weatherApiKey: String
        get() = currentUserId?.let(apiKeyStorage::getWeatherApiKey).orEmpty()

    /** True when [pluginId] has a configured API key and the user has not uninstalled it. */
    fun isPluginInstalled(
        pluginId: String,
        apiKey: (ApiKeyStorage, String) -> String?,
    ): Boolean {
        val userId = authService.currentUser()?.uid ?: return false
        return apiKey(apiKeyStorage, userId)?.isNotBlank() == true &&
            !apiKeyStorage.isServicePluginUninstalled(pluginId, userId)
    }
}
