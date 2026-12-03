package com.naira.assistant.presentation.plugins

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.auth.FirebaseAuth
import com.naira.assistant.core.sync.FirebaseApiKeyStore
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.tools.ToolRegistry
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.presentation.settings.component.ApiKeyDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val Surface = Color(0xFF0D1622)

private class PluginCategory(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val toolNames: Set<String>,
)

private data class MarketPlugin(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolNames: Set<String>,
)

private data class MarketPluginStatus(
    val plugin: MarketPlugin,
    val available: Boolean,
    val installed: Boolean,
)

private val ConfigurablePlugins = listOf(
    MarketPlugin(
        id = "weather",
        title = "Weather",
        description = "Add a WeatherAPI key to get current conditions and forecasts.",
        icon = Icons.Outlined.Public,
        toolNames = ToolRegistry.customPluginTools.getValue("weather"),
    ),
    MarketPlugin(
        id = "cricket",
        title = "Cricket",
        description = "Add a CricAPI key to get live scores and match details.",
        icon = Icons.Outlined.SportsCricket,
        toolNames = ToolRegistry.customPluginTools.getValue("cricket"),
    ),
)
private val Categories = listOf(
    PluginCategory("memory", "Memory", Icons.Outlined.Memory, setOf(
        "insert_memory", "update_memory", "remove_memory",
        "merge_memories", "search_memories", "list_memories",
    )),
    PluginCategory("notes", "Notes", Icons.AutoMirrored.Outlined.Notes, setOf(
        "create_note", "update_note", "delete_note", "list_notes", "search_notes",
    )),
    PluginCategory("todos", "Tasks", Icons.Outlined.TaskAlt, setOf(
        "create_todo", "update_todo", "delete_todo", "list_todos",
        "search_todos", "mark_todo_done", "mark_todo_undone",
    )),
    PluginCategory("reminders", "Reminders", Icons.Outlined.NotificationsNone, setOf(
        "create_reminder", "update_reminder", "delete_reminder",
        "list_reminders", "search_reminders", "snooze_reminder",
        "mark_reminder_done",
    )),
    PluginCategory("alarms", "Alarms", Icons.Outlined.Alarm, setOf(
        "create_alarm", "update_alarm", "delete_alarm",
        "list_alarms", "get_alarm", "show_alarms", "set_timer",
    )),
    PluginCategory("calendar", "Calendar", Icons.Outlined.CalendarMonth, setOf(
        "create_calendar_event", "update_calendar_event",
        "delete_calendar_event", "list_calendar_events", "get_calendar_event",
    )),
    PluginCategory("screen", "Screen control", Icons.Outlined.TouchApp, setOf(
        "capture_screen", "read_screen_text", "perform_screen_action",
    )),
    PluginCategory("apps", "Apps & device", Icons.Outlined.Apps, setOf(
        "list_installed_apps", "check_app_installed", "open_app",
        "get_device_info", "get_current_time",
    )),
    PluginCategory("switches", "Device switches", Icons.Outlined.Sensors, setOf(
        "control_flashlight", "control_bluetooth", "control_wifi",
    )),
    PluginCategory("media", "Media", Icons.Outlined.MusicNote, setOf(
        "media_playback_control", "media_volume_control",
        "get_media_status", "phone_alert_control",
    )),
    PluginCategory("youtube", "YouTube", Icons.Outlined.PlayCircle, setOf(
        "search_youtube", "get_youtube_video_info",
        "play_youtube_audio", "play_youtube_video", "control_audio_playback",
    )),
    PluginCategory("web", "Web", Icons.Outlined.Public, setOf(
        "search_wikipedia", "read_wikipedia_article",
    )),
    PluginCategory("communication", "Communication", Icons.Outlined.Mail, setOf(
        "compose_email", "find_email_contact", "compose_text_message", "share_text",
    )),
    PluginCategory("messages", "Alerts & messages", Icons.Outlined.Campaign, setOf(
        "show_toast", "show_notification",
    )),
    PluginCategory("developer", "Developer", Icons.Outlined.Terminal, setOf(
        "terminal_find_tool", "terminal_calculate", "get_naira_info",
        "random_number", "random_boolean", "random_picture",
    )),
)

@Composable
fun PluginsScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val definitions = remember { ToolRegistry.definitions }
    val keyStorage = remember(context) { ApiKeyStorage(context) }
    val apiKeySync = remember { FirebaseApiKeyStore() }
    val coroutineScope = rememberCoroutineScope()
    val userId = remember { FirebaseAuth.getInstance().currentUser?.uid }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var statusRefresh by remember { mutableIntStateOf(0) }
    var configuringPluginId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPluginId by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = selectedPluginId != null && configuringPluginId == null) {
        selectedPluginId = null
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) statusRefresh++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val configuredKeys = remember(keyStorage, userId, statusRefresh) {
        mapOf(
            "weather" to (userId?.let { uid ->
                keyStorage.getWeatherApiKey(uid)?.isNotBlank() == true &&
                    !keyStorage.isServicePluginUninstalled("weather", uid)
            } == true),
            "cricket" to (userId?.let { uid ->
                keyStorage.getCricApiKey(uid)?.isNotBlank() == true &&
                    !keyStorage.isServicePluginUninstalled("cricket", uid)
            } == true),
        )
    }
    val systemPlugins = remember(definitions) {
        Categories.filter { category ->
            definitions.any { it.name in category.toolNames }
        }
    }
    val marketPlugins = remember(definitions, configuredKeys) {
        ConfigurablePlugins.map { plugin ->
            val available = plugin.toolNames.all { name -> definitions.any { it.name == name } }
            MarketPluginStatus(
                plugin = plugin,
                available = available,
                installed = available && configuredKeys[plugin.id] == true,
            )
        }
    }
    val installedPlugins = remember(systemPlugins, marketPlugins) {
        systemPlugins + marketPlugins
            .filter { it.installed }
            .map { status ->
                PluginCategory(
                    id = status.plugin.id,
                    title = status.plugin.title,
                    icon = status.plugin.icon,
                    toolNames = status.plugin.toolNames,
                )
            }
    }

    var query by rememberSaveable { mutableStateOf("") }
    val trimmedQuery = query.trim()
    val visibleSystemPlugins = remember(systemPlugins, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            systemPlugins
        } else {
            systemPlugins.filter { plugin ->
                plugin.title.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val visibleCustomPlugins = remember(marketPlugins, trimmedQuery) {
        marketPlugins.filter { status ->
            val plugin = status.plugin
            status.available &&
                (trimmedQuery.isEmpty() ||
                    plugin.title.contains(trimmedQuery, ignoreCase = true) ||
                    plugin.description.contains(trimmedQuery, ignoreCase = true))
        }
    }

    fun saveConfiguredPluginKey(plugin: MarketPlugin, key: String) {
        val signedInUserId = userId
        if (signedInUserId == null) {
            Toast.makeText(context, "Sign in before saving an API key.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            savePluginApiKey(plugin.id, signedInUserId, key, keyStorage)
            configuringPluginId = null
            statusRefresh++
            syncPluginApiKey(apiKeySync, coroutineScope, context, plugin.id, key)
        } catch (error: Exception) {
            Toast.makeText(
                context,
                error.message ?: "Couldn't save the ${plugin.title} API key.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val selectedCategory = installedPlugins.firstOrNull { it.id == selectedPluginId }
        ?: Categories.firstOrNull { it.id == selectedPluginId }
    val selectedMarketPlugin = ConfigurablePlugins.firstOrNull { it.id == selectedPluginId }

    if (selectedPluginId == null) {
        Column(
            modifier
                .fillMaxSize()
                .background(Night)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            SearchField(query = query, onQueryChange = { query = it })

            if (visibleSystemPlugins.isEmpty() && visibleCustomPlugins.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                ) {
                    item(key = "system-header") {
                        SectionHeader(title = "System plugins", count = visibleSystemPlugins.size)
                    }
                    item(key = "system-plugins") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(
                                count = visibleSystemPlugins.size,
                                key = { index -> visibleSystemPlugins[index].id },
                            ) { index ->
                                val category = visibleSystemPlugins[index]
                                InstalledPluginCard(
                                    category = category,
                                    onClick = { selectedPluginId = category.id },
                                )
                            }
                        }
                    }
                    item(key = "custom-header") {
                        SectionHeader(title = "Custom plugins", count = visibleCustomPlugins.size)
                    }
                    if (visibleCustomPlugins.isEmpty()) {
                        item(key = "custom-empty") {
                            SectionEmptyMessage("No custom plugins match your search.")
                        }
                    } else {
                        items(
                            count = visibleCustomPlugins.size,
                            key = { index -> "custom:${visibleCustomPlugins[index].plugin.id}" },
                        ) { index ->
                            val status = visibleCustomPlugins[index]
                            MarketPluginRow(
                                plugin = status.plugin,
                                installed = status.installed,
                                onClick = { selectedPluginId = status.plugin.id },
                            )
                        }
                    }
                }
            }
        }
    } else if (selectedCategory != null || selectedMarketPlugin != null) {
        val pluginId = selectedPluginId.orEmpty()
        val title = selectedCategory?.title ?: selectedMarketPlugin?.title
        val icon = selectedCategory?.icon ?: selectedMarketPlugin?.icon
        val tools = selectedCategory?.toolNames?.toList() ?: selectedMarketPlugin?.toolNames?.toList()
        val isCustomPlugin = selectedMarketPlugin != null
        val description = selectedMarketPlugin?.description
            ?: "Explore the ${title.orEmpty().lowercase()} tools available in Naira."
        val isInstalled = installedPlugins.any { it.id == pluginId }

        if (title != null && icon != null && tools != null) {
            DescriptionScreen(
                title = title,
                description = description,
                icon = icon,
                tools = tools,
                isInstalled = isInstalled,
                isCustomPlugin = isCustomPlugin,
                onBack = { selectedPluginId = null },
                actionLabel = selectedMarketPlugin?.let {
                    if (isInstalled) "Manage API key" else "Set up API key"
                },
                onAction = selectedMarketPlugin?.let {
                    { configuringPluginId = it.id }
                },
                onUninstall = selectedMarketPlugin?.takeIf { isInstalled }?.let {
                    { saveConfiguredPluginKey(it, "") }
                },
            )
        }
    }

    val configuringPlugin = ConfigurablePlugins.firstOrNull { it.id == configuringPluginId }
    configuringPlugin?.let { plugin ->
        val initialKey = when (plugin.id) {
            "weather" -> userId?.let(keyStorage::getWeatherApiKey).orEmpty()
            "cricket" -> userId?.let(keyStorage::getCricApiKey).orEmpty()
            else -> ""
        }
        ApiKeyDialog(
            title = "${plugin.title} API key",
            placeholder = when (plugin.id) {
                "weather" -> "Enter your free WeatherAPI key"
                "cricket" -> "Enter your CricAPI key"
                else -> "Enter your API key"
            },
            description = plugin.description,
            initialKey = initialKey,
            onSave = { key -> saveConfiguredPluginKey(plugin, key) },
            onRemove = { saveConfiguredPluginKey(plugin, "") },
            onDismiss = { configuringPluginId = null },
        )
    }
}

private fun savePluginApiKey(
    pluginId: String,
    userId: String,
    key: String,
    storage: ApiKeyStorage,
) {
    when (pluginId) {
        "weather" -> storage.saveWeatherApiKey(userId, key)
        "cricket" -> storage.saveCricApiKey(userId, key)
        else -> error("Unsupported configurable plugin: $pluginId")
    }
}

private fun syncPluginApiKey(
    apiKeySync: FirebaseApiKeyStore,
    coroutineScope: CoroutineScope,
    context: Context,
    pluginId: String,
    key: String,
) {
    val service = when (pluginId) {
        "weather" -> "weatherapi"
        "cricket" -> "cricapi"
        else -> error("Unsupported configurable plugin: $pluginId")
    }
    coroutineScope.launch {
        val synced = try {
            if (key.isBlank()) apiKeySync.deleteServiceKey(service)
            else apiKeySync.pushServiceKey(service, key)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
        if (!synced) Toast.makeText(
            context,
            "Change saved on this device, but cloud sync failed.",
            Toast.LENGTH_LONG,
        ).show()
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        placeholder = { Text("Search plugins", color = TextSoft, fontSize = 14.sp) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = TextSoft,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = TextSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextHigh,
            unfocusedTextColor = TextHigh,
            cursorColor = Aqua,
            focusedBorderColor = Aqua.copy(alpha = 0.7f),
            unfocusedBorderColor = CardStroke.copy(alpha = 0.7f),
            focusedContainerColor = Surface,
            unfocusedContainerColor = Surface,
        ),
    )
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 14.dp, end = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = TextHigh,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            color = TextSoft,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun InstalledPluginCard(
    category: PluginCategory,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, CardStroke.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = category.title,
            tint = Aqua,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun MarketPluginRow(
    plugin: MarketPlugin,
    installed: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, CardStroke.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Aqua.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = plugin.icon,
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = plugin.title,
                color = TextHigh,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = plugin.description,
                color = TextSoft,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = if (installed) Icons.Outlined.CheckCircle else Icons.Outlined.Add,
            contentDescription = if (installed) "Installed" else "Set up ${plugin.title}",
            tint = Aqua,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SectionEmptyMessage(message: String) {
    Text(
        text = message,
        color = TextSoft,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

@Composable
private fun EmptyState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.Extension,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.4f),
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "No matching plugins",
                color = TextHigh,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Try another plugin name.",
                color = TextSoft,
                fontSize = 13.sp,
            )
        }
    }
}
