package com.naira.assistant.presentation.main

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naira.assistant.NairaApp
import com.naira.assistant.core.database.reminder.ReminderStatus
import com.naira.assistant.core.service.CloudSettingsRepository
import com.naira.assistant.core.service.CloudSettingsSyncResult
import com.naira.assistant.core.service.SharedCloudSettingsLocalStore
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseCloudSettingsRemoteStore
import com.naira.assistant.core.service.weather.WeatherService
import com.naira.assistant.core.sync.SupabaseReminderRepository
import com.naira.assistant.core.util.GreetingProvider
import com.naira.assistant.domain.settings.AccountSettingsStorage
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.AssistantSettingsStorage
import com.naira.assistant.domain.settings.InterfaceSettingsStorage
import com.naira.assistant.domain.settings.sttLanguageTag
import com.naira.assistant.presentation.main.component.AppDrawer
import com.naira.assistant.presentation.main.component.AssistantNavigation
import com.naira.assistant.presentation.main.component.DrawerAction
import com.naira.assistant.presentation.main.component.Header
import com.naira.assistant.presentation.main.component.ImageViewerDialog
import com.naira.assistant.presentation.main.component.MusicPlayerDialog
import com.naira.assistant.presentation.main.component.SpaceContainer
import com.naira.assistant.presentation.main.component.VideoPlayerDialog
import com.naira.assistant.presentation.main.pages.ChatPage
import com.naira.assistant.presentation.main.pages.CustomizePage
import com.naira.assistant.presentation.main.pages.ExplorePage
import com.naira.assistant.presentation.main.pages.HomePage
import com.naira.assistant.presentation.main.pages.NotificationsPage
import com.naira.assistant.presentation.main.pages.RecentPage
import com.naira.assistant.presentation.main.pages.WeatherSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

/** Tab indexes used by [AssistantNavigation]. Index 2 is the center mic slot, not a page. */
private object Tab {
    const val HOME = 0
    const val CHAT = 1
    const val RECENT = 3
    const val EXPLORE = 4
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    context: Context = LocalContext.current,
    viewModel: AssistantViewModel = defaultAssistantViewModel(context),
    onOpenSettings: () -> Unit = {},
    onOpenSchedule: () -> Unit = {},
    onOpenPlugins: () -> Unit = {},
    onOpenSkills: () -> Unit = {},
    onOpenMemories: () -> Unit = {},
    onDrawerAction: (DrawerAction) -> Unit = {},
) {
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // --- UI state -----------------------------------------------------------
    var selectedTab by rememberSaveable { mutableIntStateOf(Tab.HOME) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showMusicPlayer by rememberSaveable { mutableStateOf(false) }
    var showCustomize by rememberSaveable { mutableStateOf(false) }
    var viewedImage by remember { mutableStateOf<String?>(null) }

    // --- Stable singletons --------------------------------------------------
    val accountStorage = remember(appContext) { AccountSettingsStorage(appContext) }
    val apiKeyStorage = remember(appContext) { ApiKeyStorage(appContext) }
    val assistantSettingsStorage = remember(appContext) { AssistantSettingsStorage(appContext) }
    val interfaceSettingsStorage = remember(appContext) { InterfaceSettingsStorage(appContext) }
    val authService = remember { SupabaseAuthService() }
    val reminderRepository = remember { SupabaseReminderRepository.getInstance() }
    val cloudSettingsRepository = remember(appContext, authService) {
        CloudSettingsRepository(
            local = SharedCloudSettingsLocalStore(appContext),
            remote = SupabaseCloudSettingsRemoteStore(),
            currentUserId = { authService.currentUser()?.uid },
        )
    }

    // --- Local settings state -----------------------------------------------
    // Note: initial read is synchronous (SharedPreferences). Acceptable here
    // because MainScreen only mounts *after* Splash already did network I/O.
    // If cold-start profiling shows this is hot, migrate to `produceState`
    // with Dispatchers.IO + a placeholder.
    var displayName by remember(appContext) {
        mutableStateOf(loadDisplayName(accountStorage))
    }
    var voiceLanguage by remember(appContext) {
        mutableStateOf(loadVoiceLanguage(assistantSettingsStorage))
    }
    var assistantAvatarType by remember(appContext) { mutableStateOf(interfaceSettingsStorage.assistantAvatarType()) }
    var assistantAvatarImageUri by remember(appContext) { mutableStateOf(interfaceSettingsStorage.assistantAvatarImageUri()) }
    var greetingText by remember { mutableStateOf(GreetingProvider().currentMessage()) }
    var weather by remember { mutableStateOf<WeatherSummary?>(null) }
    var weatherStatus by remember { mutableStateOf<String?>(null) }

    suspend fun refreshWeather() {
        val userId = authService.currentUser()?.uid
        val weatherApiKey = userId?.let(apiKeyStorage::getWeatherApiKey).orEmpty()
        if (weatherApiKey.isBlank()) {
            weather = null
            weatherStatus = "Set up a free WeatherAPI key in Settings"
            return
        }
        try {
            weatherStatus = "Refreshing weather"
            val report = withContext(Dispatchers.IO) {
                WeatherService.currentForDhaka(weatherApiKey)
            }
            weather = WeatherSummary(
                location = report.location,
                condition = report.condition,
                temperatureC = report.temperatureC.toInt(),
            )
            weatherStatus = null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep the last successful conditions visible during network loss.
            if (weather == null) weatherStatus = "Weather unavailable"
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            refreshWeather()
            delay(30 * 60 * 1000L)
        }
    }

    // Re-read on every resume. Setting mutableState to the same value is a
    // no-op, so redundant reads at startup cost nothing visually.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        displayName = loadDisplayName(accountStorage)
        voiceLanguage = loadVoiceLanguage(assistantSettingsStorage)
        greetingText = GreetingProvider().currentMessage()
        scope.launch { refreshWeather() }
        viewModel.refreshSettings()
        // Reminders may have changed while backgrounded; pull fresh data.
        scope.launch { reminderRepository.refresh() }
    }

    // One-shot cloud sync. Failure must not crash the composition — local
    // settings are authoritative, remote is best-effort.
    LaunchedEffect(cloudSettingsRepository) {
        try {
            val result = cloudSettingsRepository.synchronize()
            if (result is CloudSettingsSyncResult.Synced) viewModel.refreshSettings()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // TODO: forward to Crashlytics once integrated.
        }
    }

    // --- Voice + chat -------------------------------------------------------
    val voice = rememberVoiceSession()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val chatBusyStatus by viewModel.busyStatus.collectAsStateWithLifecycle()
    val chatAwaitingApproval by viewModel.awaitingApproval.collectAsStateWithLifecycle()
    val chatSessions by viewModel.chatSessions.collectAsStateWithLifecycle()
    val currentSessionMood by viewModel.currentSessionMood.collectAsStateWithLifecycle()
    val pendingVideo by viewModel.pendingVideo.collectAsStateWithLifecycle()
    val isImeVisible = WindowInsets.isImeVisible

    // --- Reminders ----------------------------------------------------------
    val reminders by reminderRepository.observeAll().collectAsStateWithLifecycle()
    val upcomingReminders = remember(reminders) {
        reminders
            .filter { it.status == ReminderStatus.ACTIVE || it.status == ReminderStatus.SNOOZED }
            .sortedBy {
                if (it.status == ReminderStatus.SNOOZED && it.snoozedUntilMs > 0) it.snoozedUntilMs
                else it.nextTriggerMs
            }
    }

    // --- Back handling ------------------------------------------------------
    // Drawer takes precedence over tab pop. Both are more important than
    // letting the activity finish.
    BackHandler(
        enabled = drawerState.isOpen || showNotifications || showCustomize || selectedTab != Tab.HOME,
    ) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else if (showNotifications) {
            showNotifications = false
        } else if (showCustomize) {
            showCustomize = false
        } else {
            selectedTab = Tab.HOME
        }
    }

    ModalNavigationDrawer(
        modifier = modifier,
        drawerState = drawerState,
        // Edge-swipe to open only on Home (avoids conflicts on Chat).
        // Edge-swipe to close works whenever the drawer is open.
        gesturesEnabled = drawerState.isOpen || selectedTab == Tab.HOME,
        drawerContent = {
            AppDrawer(
                // Keep the drawer identity label in sync with the current account name.
                displayName = displayName,
                greeting = greetingText,
                onAction = { action ->
                    scope.launch { drawerState.close() }
                    when (action) {
                        DrawerAction.CUSTOMIZE -> showCustomize = true
                        DrawerAction.SETTINGS -> onOpenSettings()
                        DrawerAction.PLUGINS -> onOpenPlugins()
                        DrawerAction.KNOWLEDGE -> onOpenSkills()
                        DrawerAction.MEMORIES -> onOpenMemories()
                        else -> onDrawerAction(action)
                    }
                },
            )
        },
    ) {
        SpaceContainer(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    if (!isImeVisible && !showCustomize && !showNotifications) {
                        AssistantNavigation(
                            selectedTab,
                            voice.state,
                            onSelect = { selectedTab = it },
                            onMicClick = { voice.onMicClick() },
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        Modifier
                            .widthIn(max = 1000.dp)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                    ) {
                        Header(
                            onMenuClick = { scope.launch { drawerState.open() } },
                            onNotificationsClick = { showNotifications = true },
                            notificationCount = upcomingReminders.size,
                        )
                        if (showNotifications) {
                            NotificationsPage(
                                reminders = upcomingReminders,
                                onBack = { showNotifications = false },
                                onOpenSchedule = {
                                    showNotifications = false
                                    onOpenSchedule()
                                },
                            )
                        } else if (showCustomize) {
                            CustomizePage(
                                avatarType = assistantAvatarType,
                                avatarImageUri = assistantAvatarImageUri,
                                onSelectType = { type ->
                                    assistantAvatarType = type
                                    interfaceSettingsStorage.setAssistantAvatarType(type)
                                },
                                onImageSelected = { uri ->
                                    assistantAvatarImageUri = uri
                                    interfaceSettingsStorage.setAssistantAvatarImageUri(uri)
                                },
                                onBack = { showCustomize = false },
                            )
                        } else when (selectedTab) {
                            Tab.CHAT -> ChatPage(
                                messages = messages,
                                busyStatus = chatBusyStatus,
                                awaitingApproval = chatAwaitingApproval,
                                onSend = { text, imageUri -> viewModel.sendMessageStream(text, imageUri) },
                                onOpenImage = { imageUri -> viewedImage = imageUri },
                                onResolveTool = viewModel::resolveToolApproval,
                                onClearChat = viewModel::newChat,
                                onStop = viewModel::cancelCurrent,
                            )
                            Tab.RECENT -> RecentPage(
                                sessions = chatSessions,
                                onOpenSession = { id ->
                                    viewModel.openSession(id)
                                    selectedTab = Tab.CHAT
                                },
                                onDeleteSession = viewModel::deleteSession,
                            )
                            Tab.EXPLORE -> ExplorePage()
                            // HOME, plus defensively any unexpected index (2 = mic slot).
                            else -> HomePage(
                                voice = voice.state,
                                displayName = displayName,
                                weather = weather,
                                weatherStatus = weatherStatus,
                                mood = currentSessionMood,
                                onMusicClick = { showMusicPlayer = true },
                                avatarType = assistantAvatarType,
                                avatarImageUri = assistantAvatarImageUri,
                            )
                        }
                    }
                }
            }
        }

        viewedImage?.let { imageUri ->
            ImageViewerDialog(
                imageUrl = imageUri,
                onDismiss = { viewedImage = null },
            )
        }

        if (showMusicPlayer) {
            MusicPlayerDialog(
                onDismiss = { showMusicPlayer = false },
            )
        }

        // Video popup for `play_stream_video`. Shown from the chat screen because
        // that is where the user is when they ask to watch something.
        pendingVideo?.let { request ->
            VideoPlayerDialog(
                request = request,
                onDismiss = viewModel::dismissVideo,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Helpers                                                            */
/* ------------------------------------------------------------------ */

@Composable
private fun defaultAssistantViewModel(context: Context): AssistantViewModel {
    return (context.applicationContext as NairaApp).assistantViewModel()
}

private fun loadDisplayName(storage: AccountSettingsStorage): String =
    storage.getUserName().ifBlank { "User" }

private fun loadVoiceLanguage(storage: AssistantSettingsStorage): String =
    storage.getLanguage().sttLanguageTag()
