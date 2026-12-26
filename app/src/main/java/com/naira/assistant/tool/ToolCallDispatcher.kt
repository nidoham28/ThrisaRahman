package com.naira.assistant.tool

import android.content.Context
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.DELEGATE_TOOL_NAME
import com.naira.assistant.core.database.alarm.SqliteAlarmDatabase
import com.naira.assistant.core.database.note.SqliteNoteDatabase
import com.naira.assistant.core.database.reminder.ReminderRepository
import com.naira.assistant.core.database.todo.SqliteTodoDatabase
import com.naira.assistant.core.sandbox.SandboxNativeBinaries
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.sync.SupabaseReminderRepository
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeCheckAppInstalled
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeListInstalledApps
import com.naira.assistant.core.tools.executor.AppToolExecutor.executeOpenApp
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeEmail
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeFindEmailContact
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeMessage
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeShareText
import com.naira.assistant.core.tools.executor.CricketToolExecutor
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeBluetoothControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeFlashlightControl
import com.naira.assistant.core.tools.executor.DeviceToggleToolExecutor.executeWifiControl
import com.naira.assistant.core.tools.executor.DeviceToolExecutor.executeGetDeviceInfo
import com.naira.assistant.core.tools.executor.executeNairaDeveloperInfo
import com.naira.assistant.core.tools.executor.RandomPictureResult
import com.naira.assistant.core.tools.executor.RandomToolExecutor
import com.naira.assistant.core.tools.executor.StreamToolExecutor
import com.naira.assistant.core.tools.executor.WikipediaToolExecutor
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeGetMediaStatus
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaPlaybackControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executeMediaVolumeControl
import com.naira.assistant.core.tools.executor.MediaToolExecutor.executePhoneAlertControl
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowNotification
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.executeShowToast
import com.naira.assistant.core.tools.executor.ScreenToolExecutor
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeCaptureScreen
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executePerformScreenAction
import com.naira.assistant.core.tools.executor.ScreenToolExecutor.executeReadScreenText
import com.naira.assistant.core.tools.executor.TimeToolExecutor.executeGetCurrentTime
import com.naira.assistant.core.tools.executor.TerminalToolExecutor
import com.naira.assistant.core.tools.executor.executeWeatherReport
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.EmailContactStorage
import com.naira.assistant.domain.settings.SandboxSettingsStorage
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
import com.naira.assistant.tool.builtin.TERMINAL_MANAGEMENT_TOOL_NAME
import com.naira.assistant.tool.builtin.TERMINAL_SETUP_PATH
import com.naira.assistant.tool.builtin.terminalApprovalRequired
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.database.AndroidCalendarStore
import com.naira.assistant.tool.database.SqliteTodoStore
import com.naira.assistant.tool.database.SqliteNotesStore
import com.naira.assistant.tool.database.AndroidAlarmStore
import com.naira.assistant.tool.database.RepositoryReminderStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private val toolJson = Json { ignoreUnknownKeys = true }

private suspend fun <T> executeManagementCall(
    call: FunctionCall,
    deserializer: DeserializationStrategy<T>,
    execute: suspend (T) -> String,
): JsonObject {
    val arguments = try {
        toolJson.decodeFromJsonElement(deserializer, call.args)
    } catch (error: Exception) {
        return managementResult("Error: Invalid arguments for '${call.name}': ${error.message}")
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

/** Applies app-level tool policy and routes a model tool request to its handler. */
class ToolCallDispatcher(
    context: Context,
    private val executeRegisteredTool: suspend (FunctionCall) -> JsonObject,
    private val executeSpecialists: suspend (FunctionCall) -> AssistantToolResult,
    /**
     * Whether the caller can pause a tool call for the user's on-screen approval. The chat agent
     * runner can; the Live voice session cannot, so it must be refused actions that need one.
     */
    private val approvalsEnabled: Boolean = true,
) {
    private val appContext = context.applicationContext

    private suspend fun executeRandomManagementTool(call: FunctionCall): AssistantToolResult {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
        return if (action == "random_picture") {
            executeRandomPictureTool(call)
        } else {
            AssistantToolResult(executeRegisteredTool(call))
        }
    }

    suspend fun execute(call: FunctionCall): AssistantToolResult {
        if (call.name == DELEGATE_TOOL_NAME) return executeSpecialists(call)

        if (!CommandExecution.isToolAvailable(appContext, call.name)) {
            if (call.name == TERMINAL_MANAGEMENT_TOOL_NAME) {
                val guidance = CommandExecution.terminalUnavailableGuidance(appContext)
                if (guidance != null) {
                    return AssistantToolResult(error("The local terminal is unavailable. $guidance"))
                }
            }
            return AssistantToolResult(error("This plugin is not installed. Set it up in Plugins before using it."))
        }

        if (ToolRegistry.find(call.name) == null) {
            return AssistantToolResult(error("Unknown tool '${call.name}'."))
        }

        ToolExecutor.validate(checkNotNull(ToolRegistry.find(call.name)), call.args)?.let { validationError ->
            return AssistantToolResult(error(validationError))
        }

        return when (call.name) {
            "phone_control" -> executePhoneControlTool(call)
            "random_management" -> executeRandomManagementTool(call)
            TERMINAL_MANAGEMENT_TOOL_NAME -> executeTerminalManagementTool(call)
            else -> AssistantToolResult(
                if (call.name in ioBoundToolNames) {
                    withContext(Dispatchers.IO) { executeRegisteredTool(call) }
                } else {
                    executeRegisteredTool(call)
                }
            )
        }
    }

    private suspend fun executeTerminalManagementTool(call: FunctionCall): AssistantToolResult {
        // Approval is enforced by the chat agent runner before a call reaches this dispatcher.
        // A caller without that step must refuse gated actions rather than run them unapproved.
        if (!approvalsEnabled) {
            terminalApprovalRequired(call)?.let { action ->
                return AssistantToolResult(
                    error(
                        "'$action' needs the user's approval on screen before it can run, and this session " +
                            "cannot ask for it. Ask the user to request it in the chat and confirm it there.",
                    ),
                )
            }
        }
        val outcome = try {
            withContext(Dispatchers.IO) { TerminalToolExecutor.execute(call, appContext) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            return AssistantToolResult(toolFailure(call.name, exception))
        }
        val response = runCatching {
            Json.parseToJsonElement(outcome.envelope) as? JsonObject
        }.getOrNull() ?: buildJsonObject { put("result", outcome.envelope) }
        return AssistantToolResult(response = response, text = outcome.modelText)
    }

    private suspend fun executePhoneControlTool(call: FunctionCall): AssistantToolResult {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
        return when (action) {
            in screenPhoneActions -> executeScreenTool(call) { executeRegisteredTool(call) }
            "list_apps", "open_app" -> AssistantToolResult(
                withContext(Dispatchers.IO) { executeRegisteredTool(call) },
            )
            else -> AssistantToolResult(executeRegisteredTool(call))
        }
    }

    /**
     * Runs a screen tool inside the same failure contract as registered tools:
     * an executor exception becomes a structured error JSON instead of escaping
     * [execute] uncaught, and the last capture is still released to the caller.
     */
    private suspend fun executeScreenTool(
        call: FunctionCall,
        block: suspend () -> JsonObject,
    ): AssistantToolResult {
        val response = try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            toolFailure(call.name, exception)
        }
        return AssistantToolResult(
            response = response,
            image = ScreenToolExecutor.consumeLastCapture(),
        )
    }

    /**
     * Runs the random-picture tool with the same failure contract as screen
     * tools: exceptions become structured error JSON, and the picked photo is
     * attached to the result for display in the conversation.
     */
    private suspend fun executeRandomPictureTool(
        call: FunctionCall,
    ): AssistantToolResult {
        val outcome = try {
            withContext(Dispatchers.IO) { RandomToolExecutor.executeRandomPicture(call, appContext) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            RandomPictureResult(toolFailure(call.name, exception), null)
        }
        return AssistantToolResult(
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

}

object CommandExecution {

    private fun executeCommunicationManagement(
        call: FunctionCall,
        context: Context,
        emailContactStorage: EmailContactStorage,
        userId: String?,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid communication action is required.")
            }
        val actionCall = managementActionCall(call, action)

        return when (action) {
            "find_email_contact" ->
                executeFindEmailContact(actionCall, emailContactStorage, userId)

            "compose_email" ->
                executeComposeEmail(
                    actionCall,
                    context,
                    emailContactStorage.getContacts(userId),
                )

            "compose_message" -> executeComposeMessage(actionCall, context)
            "share_text" -> executeShareText(actionCall, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown communication action '$action'.")
            }
        }
    }

    private suspend fun executeMultimediaManagement(
        call: FunctionCall,
        context: Context,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid multimedia management action is required.")
            }
        val actionCall = managementActionCall(
            call,
            action,
            useOperation = action in setOf(
                "media_playback_control",
                "media_volume_control",
                "control_stream_playback",
            ),
        )
        return when (action) {
            "media_playback_control" -> executeMediaPlaybackControl(actionCall, context)
            "media_volume_control" -> executeMediaVolumeControl(actionCall, context)
            "get_media_status" -> executeGetMediaStatus(context)
            "search_stream" -> StreamToolExecutor.executeSearch(call)
            "get_stream_info" -> StreamToolExecutor.executeVideoInfo(call)
            "play_stream_audio" -> StreamToolExecutor.executePlayAudio(call)
            "play_stream_video" -> StreamToolExecutor.executePlayVideo(call)
            "control_stream_playback" -> StreamToolExecutor.executeControlAudio(actionCall)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown multimedia management action '$action'.")
            }
        }
    }

    private fun executeNairaInformation(call: FunctionCall): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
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
        return executeNairaDeveloperInfo(managementActionCall(call, action))
    }

    private suspend fun executeWikipediaManagement(call: FunctionCall): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid Wikipedia management action is required.")
            }
        val actionCall = managementActionCall(call, action)
        return when (action) {
            "search_wikipedia" -> WikipediaToolExecutor.search(actionCall)
            "read_wikipedia_article" -> WikipediaToolExecutor.readArticle(actionCall)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown Wikipedia management action '$action'.")
            }
        }
    }

    private suspend fun executeLiveCricketReport(
        call: FunctionCall,
        cricketToolExecutor: CricketToolExecutor,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid cricket information action is required.")
            }
        val actionCall = managementActionCall(call, action)
        return when (action) {
            "get_live_cricket_scores" -> cricketToolExecutor.getLiveScores()
            "get_cricket_matches" -> cricketToolExecutor.getMatches(actionCall)
            "get_cricket_scorecard" -> cricketToolExecutor.getScorecard(actionCall)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown cricket information action '$action'.")
            }
        }
    }

    private fun executeRandomManagement(
        call: FunctionCall,
        context: Context,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid random management action is required.")
            }
        val actionCall = managementActionCall(call, action)
        return when (action) {
            "random_number" -> RandomToolExecutor.executeRandomNumber(actionCall)
            "random_boolean" -> RandomToolExecutor.executeRandomBoolean(actionCall)
            "random_picture" -> RandomToolExecutor.executeRandomPicture(actionCall, context).response
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown random management action '$action'.")
            }
        }
    }

    private fun executeDeviceManagement(
        call: FunctionCall,
        context: Context,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid device management action is required.")
            }

        val actionCall = managementActionCall(
            call,
            action,
            useOperation = action in setOf(
                "control_flashlight",
                "control_bluetooth",
                "control_wifi",
            ),
        )
        return when (action) {
            "get_current_time" -> executeGetCurrentTime(actionCall)
            "get_device_info" -> executeGetDeviceInfo(actionCall, context)
            "control_flashlight" -> executeFlashlightControl(actionCall, context)
            "control_bluetooth" -> executeBluetoothControl(actionCall, context)
            "control_wifi" -> executeWifiControl(actionCall, context)
            "check_app_installed" -> executeCheckAppInstalled(actionCall, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown device management action '$action'.")
            }
        }
    }

    private suspend fun executePhoneControl(
        call: FunctionCall,
        context: Context,
    ): JsonObject {
        val action = (call.args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return buildJsonObject {
                put("success", false)
                put("error", "A valid phone control action is required.")
            }
        val actionCall = phoneActionCall(call)

        return when (action) {
            "read_screen" -> executeReadScreenText(
                actionCall.copy(name = "read_screen_text"),
                context,
            )
            "capture_screen" -> executeCaptureScreen(
                actionCall.copy(name = "capture_screen"),
                context,
            )
            "tap" -> {
                val tapCount = (call.args["tap_count"] as? JsonPrimitive)?.intOrNull ?: 1
                val target = (call.args["target"] as? JsonPrimitive)?.contentOrNull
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
                    phoneActionCall(call, screenAction, removeTapCount = true),
                    context,
                )
            }
            "long_press", "set_text", "swipe", "back", "home", "recents",
            "notifications", "quick_settings" -> {
                val screenAction = if (action == "set_text") "type_text" else action
                executePerformScreenAction(
                    phoneActionCall(call, screenAction),
                    context,
                )
            }
            "scroll" -> {
                val direction = (call.args["direction"] as? JsonPrimitive)?.contentOrNull
                val screenAction = when (direction) {
                    "up" -> "scroll_up"
                    "down" -> "scroll_down"
                    else -> "scroll_element"
                }
                executePerformScreenAction(
                    phoneActionCall(call, screenAction),
                    context,
                )
            }
            "list_apps" -> executeListInstalledApps(
                actionCall.copy(name = "list_installed_apps"),
                context,
            )
            "open_app" -> executeOpenApp(
                actionCall.copy(name = "open_app"),
                context,
            )
            "phone_alert_control" -> executePhoneAlertControl(
                phoneActionCall(call, operationAsAction = true)
                    .copy(name = "phone_alert_control"),
                context,
            )
            "show_notification" -> executeShowNotification(
                actionCall.copy(name = "show_notification"),
                context,
            )
            "show_toast" -> executeShowToast(
                actionCall.copy(name = "show_toast"),
                context,
            )
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown phone control action '$action'.")
            }
        }
    }

    private fun phoneActionCall(
        call: FunctionCall,
        innerAction: String? = null,
        operationAsAction: Boolean = false,
        removeTapCount: Boolean = false,
    ): FunctionCall {
        val arguments = call.args.toMutableMap()
        arguments.remove("action")
        if (operationAsAction) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        } else if (innerAction != null) {
            arguments["action"] = JsonPrimitive(innerAction)
        }
        if (removeTapCount) arguments.remove("tap_count")
        return call.copy(args = JsonObject(arguments))
    }

    private fun managementActionCall(
        call: FunctionCall,
        action: String,
        useOperation: Boolean = false,
    ): FunctionCall {
        val arguments = call.args.toMutableMap()
        arguments.remove("action")
        if (useOperation) {
            arguments.remove("operation")?.let { arguments["action"] = it }
        }
        return call.copy(
            name = action,
            args = JsonObject(arguments),
        )
    }

    /**
     * Safely extracts a string argument from a tool call.
     *
     * Rejects null, numbers, booleans, arrays, and objects.
     */
    internal fun jsonStringArg(
        call: FunctionCall,
        key: String,
    ): String? {
        val primitive = call.args[key] as? JsonPrimitive
            ?: return null

        if (!primitive.isString) return null

        return primitive.content.takeIf {
            it.isNotBlank() && it != "null"
        }
    }

    val definitions: List<ToolBlueprint>
        get() = ToolRegistry.definitions

    fun definitionsFor(context: Context): List<ToolBlueprint> {
        val enabled = ToolRegistry.definitionsForInstalledCustomPlugins(installedCustomPluginIds(context))
        return when (terminalAvailability(context)) {
            TerminalAvailability.AVAILABLE -> enabled
            else -> enabled.filterNot { it.name == TERMINAL_MANAGEMENT_TOOL_NAME }
        }
    }

    fun isToolAvailable(context: Context, toolName: String): Boolean {
        if (toolName == TERMINAL_MANAGEMENT_TOOL_NAME) {
            return terminalAvailability(context) == TerminalAvailability.AVAILABLE
        }
        val pluginId = ToolRegistry.customPluginForTool(toolName) ?: return true
        return pluginId in installedCustomPluginIds(context)
    }

    /**
     * Whether the terminal tool is offered this turn, and why it is not when it is hidden. A
     * device that cannot run the bundled PRoot binaries never sees the tool, however the
     * Local Terminal switch is set.
     */
    fun terminalAvailability(context: Context): TerminalAvailability {
        val appContext = context.applicationContext
        if (!SandboxNativeBinaries.arePresent(appContext)) return TerminalAvailability.UNSUPPORTED_DEVICE
        return if (SandboxSettingsStorage(appContext).isSandboxEnabled()) {
            TerminalAvailability.AVAILABLE
        } else {
            TerminalAvailability.DISABLED
        }
    }

    /**
     * What a user who asks for the terminal needs to hear while it is not offered, or null when
     * it is. The model receives the same text before a turn that asks for the terminal and in the
     * result of a terminal call that reaches the dispatcher anyway.
     */
    fun terminalUnavailableGuidance(context: Context): String? = when (terminalAvailability(context)) {
        TerminalAvailability.AVAILABLE -> null
        TerminalAvailability.DISABLED -> "It is switched off. To use it: Settings → Terminal → turn on Local " +
            "Terminal, then $TERMINAL_SETUP_PATH to download a Linux environment. Nothing was run."
        TerminalAvailability.UNSUPPORTED_DEVICE -> "This device cannot run it; its Linux binaries need an " +
            "arm64-v8a device. Nothing was run."
    }

    /** [terminalUnavailableGuidance] keyed by tool name; empty when the terminal is offered. */
    fun unavailableToolGuidance(context: Context): Map<String, String> =
        terminalUnavailableGuidance(context)
            ?.let { mapOf(TERMINAL_MANAGEMENT_TOOL_NAME to it) }
            .orEmpty()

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
    ): suspend (FunctionCall) -> JsonObject {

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

        return { call ->

            try {
                when (call.name) {

                    // ── Time & Device ─────────────────────────────

                    "live_weather_report" ->
                        executeWeatherReport(
                            call,
                            authService.currentUser()?.uid
                                ?.let(weatherApiKeyStorage::getWeatherApiKey)
                                .orEmpty(),
                        )

                    "device_management" ->
                        executeDeviceManagement(call, appContext)

                    "random_management" ->
                        executeRandomManagement(call, appContext)

                    // ── Naira information ───────────────────────

                    "naira_information" ->
                        executeNairaInformation(call)

                    // ── Cricket ───────────────────────────────────

                    "live_cricket_report" ->
                        executeLiveCricketReport(call, cricketToolExecutor)

                    // ── Wikipedia ─────────────────────────────────

                    "wikipedia_management" ->
                        executeWikipediaManagement(call)

                    // ── Applications ──────────────────────────────

                    // ── Communication ─────────────────────────────

                    "communicate_management" ->
                        executeCommunicationManagement(
                            call,
                            appContext,
                            emailContactStorage,
                            authService.currentUser()?.uid,
                        )

                    // ── Media ──────────────────────────────────────

                    "multimedia_management" ->
                        executeMultimediaManagement(call, appContext)

                    // ── Device Toggles ─────────────────────────────

                    // ── Calendar ───────────────────────────────────

                    "calendar_management" ->
                        executeManagementCall(call, CalendarManagementArgs.serializer()) { args ->
                            executeCalendarManagement(args, calendarStore)
                        }

                    // ── Alarms & Timers ────────────────────────────

                    "alarm_management" ->
                        executeManagementCall(call, AlarmManagementArgs.serializer()) { args ->
                            executeAlarmManagement(args, alarmStore)
                        }

                    // ── Reminders ──────────────────────────────────

                    "reminder_management" ->
                        executeManagementCall(call, ReminderManagementArgs.serializer()) { args ->
                            executeReminderManagement(args, reminderStore)
                        }

                    // ── Notes ──────────────────────────────────────

                    "notes_management" ->
                        executeManagementCall(call, NotesManagementArgs.serializer()) { args ->
                            executeNotesManagement(args, notesStore)
                        }

                    // ── To-do ──────────────────────────────────────

                    "todo_management" ->
                        executeManagementCall(call, TodoManagementArgs.serializer()) { args ->
                            executeTodoManagement(args, todoStore)
                        }

                    "phone_control" ->
                        executePhoneControl(call, appContext)

                    // ── Screen Access ──────────────────────────────

                    // ── Unknown Tool ───────────────────────────────

                    else -> buildJsonObject {
                        put(
                            "error",
                            "Unknown tool '${call.name}'. Available tools: " +
                                    definitions.joinToString { it.name } + ".",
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
                    put("error", "Tool '${call.name}' timed out. Try a narrower request.")
                }

            } catch (cancelled: CancellationException) {
                // Preserve structured concurrency.
                throw cancelled

            } catch (exception: Exception) {
                toolFailure(call.name, exception)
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

/** Why the terminal tool is or is not offered to the model on this device. */
enum class TerminalAvailability {
    /** Switched on in Settings → Terminal, on a device that can run the bundled PRoot binaries. */
    AVAILABLE,

    /** Switched off in Settings → Terminal; the tool is hidden so the model never chases it. */
    DISABLED,

    /** The device cannot run the bundled arm64-v8a PRoot binaries. */
    UNSUPPORTED_DEVICE,
}
