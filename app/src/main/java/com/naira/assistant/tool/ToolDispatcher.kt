package com.naira.assistant.tool

import android.content.Context
import com.naira.assistant.ai.DELEGATE_TOOL_NAME
import com.naira.assistant.core.database.alarm.SqliteAlarmDatabase
import com.naira.assistant.core.database.note.SqliteNoteDatabase
import com.naira.assistant.core.database.reminder.ReminderRepository
import com.naira.assistant.core.database.todo.SqliteTodoDatabase
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.sync.SupabaseReminderRepository
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeCheckAppInstalled
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeListInstalledApps
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeOpenApp
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeEmail
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeMessage
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeFindEmailContact
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeShareText
import com.naira.assistant.core.tools.executor.CricketToolExecutor
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeBluetoothControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeFlashlightControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeWifiControl
import com.naira.assistant.core.tools.executor.DeviceToolExecutor.executeGetDeviceInfo
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeGetMediaStatus
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaPlaybackControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaVolumeControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executePhoneAlertControl
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowNotification
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowToast
import com.naira.assistant.core.tools.executor.RandomPictureResult
import com.naira.assistant.core.tools.executor.RandomToolExecutor
import com.naira.assistant.core.tools.executor.ScreenToolExecutor
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeCaptureScreen
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executePerformScreenAction
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeReadScreenText
import com.naira.assistant.core.tools.executor.StreamToolExecutor
import com.naira.assistant.core.tools.executor.TimeToolExecutor.executeGetCurrentTime
import com.naira.assistant.core.tools.executor.WikipediaToolExecutor
import com.naira.assistant.core.tools.executor.executeNairaDeveloperInfo
import com.naira.assistant.core.tools.executor.executeWeatherReport
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.EmailContactStorage
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.presentation.terminal.tool.TERMINAL_MANAGEMENT_TOOL_NAME
import com.naira.assistant.presentation.terminal.tool.TerminalAvailability
import com.naira.assistant.presentation.terminal.tool.TerminalOffer
import com.naira.assistant.presentation.terminal.tool.TerminalToolExecutor
import com.naira.assistant.presentation.terminal.tool.terminalApprovalRequired
import com.naira.assistant.tool.builtin.AlarmManagementArgs
import com.naira.assistant.tool.builtin.CalendarManagementArgs
import com.naira.assistant.tool.builtin.NotesManagementArgs
import com.naira.assistant.tool.builtin.ReminderManagementArgs
import com.naira.assistant.tool.builtin.TodoManagementArgs
import com.naira.assistant.tool.builtin.executeAlarmManagement
import com.naira.assistant.tool.builtin.executeCalendarManagement
import com.naira.assistant.tool.builtin.executeNotesManagement
import com.naira.assistant.tool.builtin.executeReminderManagement
import com.naira.assistant.tool.builtin.executeTodoManagement
import com.naira.assistant.tool.database.AndroidAlarmStore
import com.naira.assistant.tool.database.AndroidCalendarStore
import com.naira.assistant.tool.database.RepositoryReminderStore
import com.naira.assistant.tool.database.SqliteNotesStore
import com.naira.assistant.tool.database.SqliteTodoStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private val toolJson = Json { ignoreUnknownKeys = true }

private suspend fun <T> executeManagementCall(
    name: String,
    args: JsonObject,
    deserializer: DeserializationStrategy<T>,
    execute: suspend (T) -> String,
): JsonObject {
    val arguments = try {
        toolJson.decodeFromJsonElement(deserializer, args)
    } catch (error: Exception) {
        return managementResult("Error: Invalid arguments for '$name': ${error.message}")
    }
    return managementResult(execute(arguments))
}

private fun managementResult(result: String): JsonObject {
    val structuredResult = if (result.trimStart().startsWith("{")) {
        Json.parseToJsonElement(result) as? JsonObject
    } else {
        null
    }
    if (structuredResult?.get("success")?.let { (it as? JsonPrimitive)?.booleanOrNull } != null) {
        return structuredResult
    }
    return if (result.startsWith("Error:")) {
        buildJsonObject {
            put("success", false)
            put("error", result.removePrefix("Error:").trim())
        }
    } else {
        buildJsonObject {
            put("success", true)
            put("result", result)
        }
    }
}

/** Applies app-level tool policy and routes a tool request to its handler. */
class ToolDispatcher(
    context: Context,
    private val executeRegisteredTool: suspend (String, JsonObject) -> JsonObject,
    private val executeSpecialists: suspend (JsonObject) -> ToolExecutionResult,
    /**
     * Whether the caller can pause a tool call for the user's on-screen approval. The chat agent
     * runner can; the Live voice session cannot, so it must be refused actions that need one.
     */
    private val approvalsEnabled: Boolean = true,
) {
    private val appContext = context.applicationContext

    private suspend fun executeRandomManagementTool(name: String, args: JsonObject): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
        return if (action == "random_picture") {
            executeRandomPictureTool(args)
        } else {
            result(executeRegisteredTool(name, args))
        }
    }

    suspend fun execute(name: String, args: JsonObject): ToolExecutionResult {
        if (name == DELEGATE_TOOL_NAME) return executeSpecialists(args)

        if (!CommandExecution.isToolAvailable(appContext, name)) {
            if (name == TERMINAL_MANAGEMENT_TOOL_NAME) {
                val guidance = CommandExecution.terminalUnavailableGuidance(appContext)
                if (guidance != null) {
                    return errorResult("The local terminal is unavailable. $guidance")
                }
            }
            return errorResult("This plugin is not installed. Set it up in Plugins before using it.")
        }

        val definition = ToolRegistry.find(name)
            ?: return errorResult("Unknown tool '$name'.")

        ToolExecutor.validate(definition, args)?.let { validationError ->
            return errorResult(validationError)
        }

        return when (name) {
            "phone_control" -> executePhoneControlTool(name, args)
            "random_management" -> executeRandomManagementTool(name, args)
            TERMINAL_MANAGEMENT_TOOL_NAME -> executeTerminalManagementTool(name, args)
            else -> result(
                if (name in ioBoundToolNames) {
                    withContext(Dispatchers.IO) { executeRegisteredTool(name, args) }
                } else {
                    executeRegisteredTool(name, args)
                }
            )
        }
    }

    private suspend fun executeTerminalManagementTool(name: String, args: JsonObject): ToolExecutionResult {
        // Approval is enforced by the chat agent runner before a call reaches this dispatcher.
        // A caller without that step must refuse gated actions rather than run them unapproved.
        if (!approvalsEnabled) {
            terminalApprovalRequired(name, args)?.let { action ->
                return errorResult(
                    "'$action' needs the user's approval on screen before it can run, and this session " +
                        "cannot ask for it. Ask the user to request it in the chat and confirm it there.",
                )
            }
        }
        val outcome = try {
            withContext(Dispatchers.IO) { TerminalToolExecutor.execute(args, appContext) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            return result(toolFailure(name, exception))
        }
        val response = runCatching {
            Json.parseToJsonElement(outcome.envelope) as? JsonObject
        }.getOrNull() ?: buildJsonObject { put("result", outcome.envelope) }
        return ToolExecutionResult(response = response, text = outcome.modelText)
    }

    private suspend fun executePhoneControlTool(name: String, args: JsonObject): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
        return when (action) {
            in screenPhoneActions -> executeScreenTool(name, args) { executeRegisteredTool(name, args) }
            "list_apps", "open_app" -> result(
                withContext(Dispatchers.IO) { executeRegisteredTool(name, args) },
            )
            else -> result(executeRegisteredTool(name, args))
        }
    }

    /**
     * Runs a screen tool inside the same failure contract as registered tools:
     * an executor exception becomes a structured error JSON instead of escaping
     * [execute] uncaught, and the last capture is still released to the caller.
     */
    private suspend fun executeScreenTool(
        name: String,
        args: JsonObject,
        block: suspend () -> JsonObject,
    ): ToolExecutionResult {
        val response = try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            toolFailure(name, exception)
        }
        return ToolExecutionResult(
            text = response.toString(),
            response = response,
            image = ScreenToolExecutor.consumeLastCapture(),
        )
    }

    /**
     * Runs the random-picture tool with the same failure contract as screen
     * tools: exceptions become structured error JSON, and the picked photo is
     * attached to the result for display in the conversation.
     */
    private suspend fun executeRandomPictureTool(args: JsonObject): ToolExecutionResult {
        val outcome = try {
            withContext(Dispatchers.IO) { RandomToolExecutor.executeRandomPicture(args, appContext) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            RandomPictureResult(toolFailure("random_management", exception), null)
        }
        return ToolExecutionResult(
            text = outcome.response.toString(),
            response = outcome.response,
            image = outcome.image,
            imageMimeType = "image/jpeg",
        )
    }

    private companion object {
        val ioBoundToolNames = setOf(
            "device_management",
            // NewPipeExtractor performs blocking network I/O.
            "multimedia_management",
        )
        val screenPhoneActions = setOf(
            "tap",
            "long_press",
            "set_text",
            "scroll",
            "swipe",
            "back",
            "home",
            "recents",
            "notifications",
            "quick_settings",
            "capture_screen",
        )
    }

    private fun error(message: String) = buildJsonObject {
        put("error", message)
    }

    private fun errorResult(message: String): ToolExecutionResult =
        ToolExecutionResult(text = error(message).toString(), isError = true)

    private fun result(response: JsonObject): ToolExecutionResult = ToolExecutionResult(
        text = response.toString(),
        response = response,
    )
}

object CommandExecution {

    private fun executeCommunicationManagement(
        name: String,
        args: JsonObject,
        context: Context,
        emailContactStorage: EmailContactStorage,
        userId: String?,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid communication action is required.")
            }
        val actionArgs = managementActionArgs(args, action)

        return when (action) {
            "find_email_contact" ->
                executeFindEmailContact(actionArgs, emailContactStorage, userId)

            "compose_email" ->
                executeComposeEmail(
                    actionArgs,
                    context,
                    emailContactStorage.getContacts(userId),
                )

            "compose_message" -> executeComposeMessage(actionArgs, context)
            "share_text" -> executeShareText(actionArgs, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown communication action '$action'.")
            }
        }
    }

    private suspend fun executeMultimediaManagement(
        args: JsonObject,
        context: Context,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid multimedia management action is required.")
            }
        val actionArgs = managementActionArgs(
            args,
            action,
            useOperation = action in setOf(
                "media_playback_control",
                "media_volume_control",
                "control_stream_playback",
            ),
        )
        return when (action) {
            "media_playback_control" -> executeMediaPlaybackControl(actionArgs, context)
            "media_volume_control" -> executeMediaVolumeControl(actionArgs, context)
            "get_media_status" -> executeGetMediaStatus(context)
            "search_stream" -> StreamToolExecutor.executeSearch(args)
            "get_stream_info" -> StreamToolExecutor.executeVideoInfo(args)
            "play_stream_audio" -> StreamToolExecutor.executePlayAudio(args)
            "play_stream_video" -> StreamToolExecutor.executePlayVideo(args)
            "control_stream_playback" -> StreamToolExecutor.executeControlAudio(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown multimedia management action '$action'.")
            }
        }
    }

    private fun executeNairaInformation(args: JsonObject): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid Naira information action is required.")
            }
        if (action != "get_naira_info") {
            return buildJsonObject {
                put("success", false)
                put("error", "Unknown Naira information action '$action'.")
            }
        }
        return executeNairaDeveloperInfo(managementActionArgs(args, action))
    }

    private suspend fun executeWikipediaManagement(args: JsonObject): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid Wikipedia management action is required.")
            }
        val actionArgs = managementActionArgs(args, action)
        return when (action) {
            "search_wikipedia" -> WikipediaToolExecutor.search(actionArgs)
            "read_wikipedia_article" -> WikipediaToolExecutor.readArticle(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown Wikipedia management action '$action'.")
            }
        }
    }

    private suspend fun executeLiveCricketReport(
        args: JsonObject,
        cricketToolExecutor: CricketToolExecutor,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid cricket information action is required.")
            }
        val actionArgs = managementActionArgs(args, action)
        return when (action) {
            "get_live_cricket_scores" -> cricketToolExecutor.getLiveScores()
            "get_cricket_matches" -> cricketToolExecutor.getMatches(actionArgs)
            "get_cricket_scorecard" -> cricketToolExecutor.getScorecard(actionArgs)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown cricket information action '$action'.")
            }
        }
    }

    private fun executeRandomManagement(
        args: JsonObject,
        context: Context,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid random management action is required.")
            }
        val actionArgs = managementActionArgs(args, action)
        return when (action) {
            "random_number" -> RandomToolExecutor.executeRandomNumber(actionArgs)
            "random_boolean" -> RandomToolExecutor.executeRandomBoolean(actionArgs)
            "random_picture" -> RandomToolExecutor.executeRandomPicture(actionArgs, context).response
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown random management action '$action'.")
            }
        }
    }

    private fun executeDeviceManagement(
        args: JsonObject,
        context: Context,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid device management action is required.")
            }

        val actionArgs = managementActionArgs(
            args,
            action,
            useOperation = action in setOf(
                "control_flashlight",
                "control_bluetooth",
                "control_wifi",
            ),
        )
        return when (action) {
            "get_current_time" -> executeGetCurrentTime(actionArgs)
            "get_device_info" -> executeGetDeviceInfo(actionArgs, context)
            "control_flashlight" -> executeFlashlightControl(actionArgs, context)
            "control_bluetooth" -> executeBluetoothControl(actionArgs, context)
            "control_wifi" -> executeWifiControl(actionArgs, context)
            "check_app_installed" -> executeCheckAppInstalled(actionArgs, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown device management action '$action'.")
            }
        }
    }

    private suspend fun executePhoneControl(
        args: JsonObject,
        context: Context,
    ): JsonObject {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid phone control action is required.")
            }

        return when (action) {
            "read_screen" -> executeReadScreenText(phoneActionArgs(args), context)
            "capture_screen" -> executeCaptureScreen(phoneActionArgs(args), context)
            "tap" -> {
                val tapCount = (args["tap_count"] as? JsonPrimitive)?.intOrNull ?: 1
                val target = (args["target"] as? JsonPrimitive)?.contentOrNull
                if (!target.isNullOrBlank() && tapCount == 2) {
                    return buildJsonObject {
                        put("success", false)
                        put("error", "A double tap needs coordinates from a fresh screenshot; semantic targets support one tap.")
                    }
                }
                val screenAction = when {
                    !target.isNullOrBlank() -> "click_element"
                    tapCount == 2 -> "double_tap"
                    else -> "tap"
                }
                executePerformScreenAction(
                    phoneActionArgs(args, screenAction, removeTapCount = true),
                    context,
                )
            }
            "long_press", "set_text", "swipe", "back", "home", "recents",
            "notifications", "quick_settings" -> {
                val screenAction = if (action == "set_text") "type_text" else action
                executePerformScreenAction(
                    phoneActionArgs(args, screenAction),
                    context,
                )
            }
            "scroll" -> {
                val direction = (args["direction"] as? JsonPrimitive)?.contentOrNull
                val screenAction = when (direction) {
                    "up" -> "scroll_up"
                    "down" -> "scroll_down"
                    else -> "scroll_element"
                }
                executePerformScreenAction(
                    phoneActionArgs(args, screenAction),
                    context,
                )
            }
            "list_apps" -> executeListInstalledApps(
                managementActionArgs(args, action),
                context,
            )
            "open_app" -> executeOpenApp(
                managementActionArgs(args, action),
                context,
            )
            "phone_alert_control" -> executePhoneAlertControl(
                phoneActionArgs(args, operationAsAction = true),
                context,
            )
            "show_notification" -> executeShowNotification(
                managementActionArgs(args, action),
                context,
            )
            "show_toast" -> executeShowToast(
                managementActionArgs(args, action),
                context,
            )
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown phone control action '$action'.")
            }
        }
    }

    private fun phoneActionArgs(
        args: JsonObject,
        innerAction: String? = null,
        operationAsAction: Boolean = false,
        removeTapCount: Boolean = false,
    ): JsonObject {
        val arguments = args.toMutableMap()
        arguments.remove("action")
        if (operationAsAction) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        } else if (innerAction != null) {
            arguments["action"] = JsonPrimitive(innerAction)
        }
        if (removeTapCount) arguments.remove("tap_count")
        return JsonObject(arguments)
    }

    private fun managementActionArgs(
        args: JsonObject,
        action: String,
        useOperation: Boolean = false,
    ): JsonObject {
        val arguments = args.toMutableMap()
        arguments.remove("action")
        if (useOperation) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        }
        return JsonObject(arguments)
    }

    /**
     * Safely extracts a string argument from a tool call.
     *
     * Rejects null, numbers, booleans, arrays, and objects.
     */
    internal fun jsonStringArg(
        args: JsonObject,
        key: String,
    ): String? {
        val primitive = args[key] as? JsonPrimitive
            ?: return null

        if (!primitive.isString) return null

        return primitive.content.takeIf {
            it.isNotBlank() && it != "null"
        }
    }

    val definitions: List<ToolDefinition>
        get() = ToolRegistry.definitions

    fun definitionsFor(context: Context): List<ToolDefinition> {
        val enabled = ToolRegistry.definitionsForInstalledCustomPlugins(installedCustomPluginIds(context))
        return when (terminalAvailability(context)) {
            TerminalAvailability.AVAILABLE -> enabled
            else -> enabled.filterNot { it.function.name == TERMINAL_MANAGEMENT_TOOL_NAME }
        }
    }

    fun isToolAvailable(context: Context, toolName: String): Boolean {
        if (toolName == TERMINAL_MANAGEMENT_TOOL_NAME) {
            return terminalAvailability(context) == TerminalAvailability.AVAILABLE
        }
        val pluginId = ToolRegistry.customPluginForTool(toolName) ?: return true
        return pluginId in installedCustomPluginIds(context)
    }

    fun terminalAvailability(context: Context): TerminalAvailability = TerminalOffer.availability(context)

    /** What a user who asks for the terminal needs to hear while it is not offered, or null when it is. */
    fun terminalUnavailableGuidance(context: Context): String? = TerminalOffer.unavailableGuidance(context)

    /** [terminalUnavailableGuidance] keyed by tool name; empty when the terminal is offered. */
    fun unavailableToolGuidance(context: Context): Map<String, String> = TerminalOffer.guidanceByTool(context)

    private fun installedCustomPluginIds(context: Context): Set<String> {
        val userId = SupabaseAuthService().currentUser()?.uid ?: return emptySet()
        val storage = ApiKeyStorage(context.applicationContext)
        return ToolRegistry.customPluginTools.keys.filterTo(mutableSetOf()) { pluginId ->
            when (pluginId) {
                "weather" -> storage.getWeatherApiKey(userId)?.isNotBlank() == true &&
                    !storage.isServicePluginUninstalled(pluginId, userId)
                "cricket" -> storage.getCricApiKey(userId)?.isNotBlank() == true &&
                    !storage.isServicePluginUninstalled(pluginId, userId)
                else -> false
            }
        }
    }

    /**
     * Creates a tool executor with application-scoped dependencies.
     *
     * Local database repositories are initialized once per executor.
     * Supabase repositories are initialized lazily when required.
     */
    fun executor(
        context: Context,
    ): suspend (String, JsonObject) -> JsonObject {

        val appContext = context.applicationContext
        val weatherApiKeyStorage = ApiKeyStorage(appContext)
        val emailContactStorage = EmailContactStorage(appContext)
        val authService = SupabaseAuthService()

        val noteRepo = SqliteNoteDatabase.getInstance(appContext)
        val todoRepo = SqliteTodoDatabase.getInstance(appContext)
        val alarmRepo = SqliteAlarmDatabase.getInstance(appContext)

        val cricketToolExecutor = CricketToolExecutor(appContext)

        val reminderRepo: ReminderRepository by lazy {
            SupabaseReminderRepository.getInstance()
        }
        val notesStore by lazy { SqliteNotesStore(noteRepo) }
        val todoStore by lazy { SqliteTodoStore(todoRepo) }
        val calendarStore by lazy { AndroidCalendarStore(appContext) }
        val reminderStore by lazy { RepositoryReminderStore(reminderRepo) }
        val alarmStore by lazy { AndroidAlarmStore(appContext, alarmRepo) }

        return { name, args ->

            try {
                when (name) {

                    // ── Time & Device ─────────────────────────────

                    "live_weather_report" ->
                        executeWeatherReport(
                            args,
                            authService.currentUser()?.uid
                                ?.let(weatherApiKeyStorage::getWeatherApiKey)
                                .orEmpty(),
                        )

                    "device_management" ->
                        executeDeviceManagement(args, appContext)

                    "random_management" ->
                        executeRandomManagement(args, appContext)

                    // ── Naira information ───────────────────────

                    "naira_information" ->
                        executeNairaInformation(args)

                    // ── Cricket ───────────────────────────────────

                    "live_cricket_report" ->
                        executeLiveCricketReport(args, cricketToolExecutor)

                    // ── Wikipedia ─────────────────────────────────

                    "wikipedia_management" ->
                        executeWikipediaManagement(args)

                    // ── Communication ─────────────────────────────

                    "communicate_management" ->
                        executeCommunicationManagement(
                            name,
                            args,
                            appContext,
                            emailContactStorage,
                            authService.currentUser()?.uid,
                        )

                    // ── Media ──────────────────────────────────────

                    "multimedia_management" ->
                        executeMultimediaManagement(args, appContext)

                    // ── Calendar ───────────────────────────────────

                    "calendar_management" ->
                        executeManagementCall(name, args, CalendarManagementArgs.serializer()) { decoded ->
                            executeCalendarManagement(decoded, calendarStore)
                        }

                    // ── Alarms & Timers ────────────────────────────

                    "alarm_management" ->
                        executeManagementCall(name, args, AlarmManagementArgs.serializer()) { decoded ->
                            executeAlarmManagement(decoded, alarmStore)
                        }

                    // ── Reminders ──────────────────────────────────

                    "reminder_management" ->
                        executeManagementCall(name, args, ReminderManagementArgs.serializer()) { decoded ->
                            executeReminderManagement(decoded, reminderStore)
                        }

                    // ── Notes ──────────────────────────────────────

                    "notes_management" ->
                        executeManagementCall(name, args, NotesManagementArgs.serializer()) { decoded ->
                            executeNotesManagement(decoded, notesStore)
                        }

                    // ── To-do ──────────────────────────────────────

                    "todo_management" ->
                        executeManagementCall(name, args, TodoManagementArgs.serializer()) { decoded ->
                            executeTodoManagement(decoded, todoStore)
                        }

                    "phone_control" ->
                        executePhoneControl(args, appContext)

                    // ── Unknown Tool ───────────────────────────────

                    else -> buildJsonObject {
                        put(
                            "error",
                            "Unknown tool '$name'. Available tools: " +
                                    definitions.joinToString { it.function.name } + ".",
                        )
                    }
                }

            } catch (timeout: TimeoutCancellationException) {
                // A tool-side withTimeout is an execution failure, not a caller
                // cancellation: report it so the model gets a result. If the
                // enclosing coroutine is genuinely being cancelled, rethrow.
                if (!currentCoroutineContext().isActive) throw timeout
                buildJsonObject {
                    put("success", false)
                    put("error", "Tool '$name' timed out. Try a narrower request.")
                }

            } catch (cancelled: CancellationException) {
                // Preserve structured concurrency.
                throw cancelled

            } catch (exception: Exception) {
                toolFailure(name, exception)
            }
        }
    }
}

/** Converts an executor exception into the structured tool-failure JSON returned to the model. */
private fun toolFailure(toolName: String, exception: Exception): JsonObject = buildJsonObject {
    put("success", false)
    put(
        "error",
        "Tool '$toolName' failed: " +
                (
                        exception.message
                            ?.takeIf { it.isNotBlank() }
                            ?: exception::class.simpleName.orEmpty()
                        ),
    )
}
