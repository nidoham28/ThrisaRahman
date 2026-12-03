package com.naira.assistant.presentation.plugins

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
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.tools.ToolRegistry
import com.naira.assistant.domain.settings.ApiKeyStorage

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
        toolNames = setOf("get_weather_report"),
    ),
    MarketPlugin(
        id = "cricket",
        title = "Cricket",
        description = "Add a CricAPI key to get live scores and match details.",
        icon = Icons.Outlined.SportsCricket,
        toolNames = setOf(
            "get_live_cricket_scores",
            "get_cricket_matches",
            "get_cricket_scorecard",
        ),
    ),
)
private val ConfigurablePluginIds = ConfigurablePlugins.mapTo(mutableSetOf()) { it.id }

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
    PluginCategory("weather", "Weather", Icons.Outlined.Public, setOf(
        "get_weather_report",
    )),
    PluginCategory("cricket", "Cricket", Icons.Outlined.SportsCricket, setOf(
        "get_live_cricket_scores", "get_cricket_matches", "get_cricket_scorecard",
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
    onConfigurePlugin: (String) -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val definitions = remember { ToolRegistry.definitions }
    val keyStorage = remember(context) { ApiKeyStorage(context) }
    val userId = remember { FirebaseAuth.getInstance().currentUser?.uid }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var statusRefresh by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) statusRefresh++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val configuredKeys = remember(keyStorage, userId, statusRefresh) {
        mapOf(
            "weather" to (userId?.let(keyStorage::getWeatherApiKey)?.isNotBlank() == true),
            "cricket" to (userId?.let(keyStorage::getCricApiKey)?.isNotBlank() == true),
        )
    }
    val installedPlugins = remember(definitions, configuredKeys) {
        Categories.filter { category ->
            definitions.any { it.name in category.toolNames } &&
                (category.id !in ConfigurablePluginIds ||
                    configuredKeys[category.id] == true)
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

    var query by rememberSaveable { mutableStateOf("") }
    val trimmedQuery = query.trim()
    val visibleInstalledPlugins = remember(installedPlugins, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            installedPlugins
        } else {
            installedPlugins.filter { plugin ->
                plugin.title.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val visibleMarketPlugins = remember(marketPlugins, trimmedQuery) {
        marketPlugins.filter { status ->
            val plugin = status.plugin
            status.available && !status.installed &&
                (trimmedQuery.isEmpty() ||
                    plugin.title.contains(trimmedQuery, ignoreCase = true) ||
                    plugin.description.contains(trimmedQuery, ignoreCase = true))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SearchField(query = query, onQueryChange = { query = it })

        if (visibleInstalledPlugins.isEmpty() && visibleMarketPlugins.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                item(key = "installed-header") {
                    SectionHeader(title = "Installed", count = visibleInstalledPlugins.size)
                }
                item(key = "installed-plugins") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                    ) {
                        items(
                            count = visibleInstalledPlugins.size,
                            key = { index -> visibleInstalledPlugins[index].id },
                        ) { index ->
                            InstalledPluginCard(visibleInstalledPlugins[index])
                        }
                    }
                }
                item(key = "market-header") {
                    SectionHeader(title = "Markets", count = visibleMarketPlugins.size)
                }
                if (visibleMarketPlugins.isEmpty()) {
                    item(key = "market-empty") {
                        SectionEmptyMessage("No market plugins match your search.")
                    }
                } else {
                    items(
                        count = visibleMarketPlugins.size,
                        key = { index -> "market:${visibleMarketPlugins[index].plugin.id}" },
                    ) { index ->
                        val plugin = visibleMarketPlugins[index].plugin
                        MarketPluginRow(
                            plugin = plugin,
                            onClick = { onConfigurePlugin(plugin.id) },
                        )
                    }
                }
            }
        }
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
) {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, CardStroke.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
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
            imageVector = Icons.Outlined.Add,
            contentDescription = "Configure ${plugin.title}",
            tint = Aqua,
            modifier = Modifier.size(26.dp),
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
