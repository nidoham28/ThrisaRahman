package com.naira.assistant.presentation.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Alarm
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.theme.WarningAccent
import com.naira.assistant.core.tools.ToolDefinition
import com.naira.assistant.core.tools.ToolRegistry

private val Surface = Color(0xFF0D1622)

private class PluginCategory(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val toolNames: Set<String>,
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
    PluginCategory("web", "Web & weather", Icons.Outlined.Public, setOf(
        "search_wikipedia", "read_wikipedia_article", "get_weather_report",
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
    assistantName: String = "Naira",
    onBack: () -> Unit = {},
) {
    val definitions = remember { ToolRegistry.definitions }
    val permissionRequired = remember { ToolRegistry.settingsPermissionRequiredNames }

    val groups = remember(definitions) {
        Categories.mapNotNull { category ->
            val tools = definitions.filter { it.name in category.toolNames }
            if (tools.isEmpty()) null else category to tools
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    val trimmedQuery = query.trim()
    val visibleGroups = remember(groups, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            groups
        } else {
            groups.mapNotNull { (category, tools) ->
                val matches = tools.filter { tool ->
                    tool.name.contains(trimmedQuery, ignoreCase = true) ||
                        tool.purpose().contains(trimmedQuery, ignoreCase = true) ||
                        category.title.contains(trimmedQuery, ignoreCase = true)
                }
                if (matches.isEmpty()) null else category to matches
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        TopBar(onBack = onBack)
        SummaryCard(groupCount = groups.size, toolCount = definitions.size)
        SearchField(query = query, onQueryChange = { query = it })

        if (visibleGroups.isEmpty()) {
            EmptyState(assistantName = assistantName)
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                visibleGroups.forEach { (category, tools) ->
                    item(key = "header:${category.id}") {
                        CategoryHeader(category = category, toolCount = tools.size)
                    }
                    items(count = tools.size, key = { index -> tools[index].name }) { index ->
                        val tool = tools[index]
                        ToolRow(
                            tool = tool,
                            requiresPermission = tool.name in permissionRequired,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                tint = TextHigh,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "Plugins",
            color = TextHigh,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SummaryCard(groupCount: Int, toolCount: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, CardStroke.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Aqua.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Extension,
                    contentDescription = null,
                    tint = Aqua,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "$toolCount capabilities in $groupCount groups",
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "These are the built-in capabilities the assistant can call. " +
                "Ask it in plain language - it picks the right one on its own.",
            color = TextSoft,
            fontSize = 13.sp,
        )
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
        placeholder = { Text("Search capabilities", color = TextSoft, fontSize = 14.sp) },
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
private fun CategoryHeader(category: PluginCategory, toolCount: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 14.dp, end = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = null,
            tint = Aqua.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = category.title,
            color = TextSoft,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = toolCount.toString(),
            color = TextSoft.copy(alpha = 0.75f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ToolRow(tool: ToolDefinition, requiresPermission: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, CardStroke.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = tool.displayTitle(),
            color = TextHigh,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val purpose = tool.purpose()
        if (purpose.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = purpose,
                color = TextSoft,
                fontSize = 12.5.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (requiresPermission) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(WarningAccent),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Asks before changing anything",
                    color = WarningAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(assistantName: String) {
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
                text = "No matching capabilities",
                color = TextHigh,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Try another word, or just ask $assistantName.",
                color = TextSoft,
                fontSize = 13.sp,
            )
        }
    }
}

private fun ToolDefinition.displayTitle(): String =
    name.split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            word.replaceFirstChar { char -> char.uppercaseChar() }
        }

private fun ToolDefinition.purpose(): String {
    val purposeLine = description.lineSequence()
        .firstOrNull { it.contains(PurposeMarker) }
        ?.substringAfter(PurposeMarker)
        ?.trim()
    val raw = purposeLine ?: description
    return raw
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !it.startsWith("-") }
        ?.replace(InlineMarkup, "")
        ?.trim()
        .orEmpty()
}

private const val PurposeMarker = "**Purpose:**"
private val InlineMarkup = Regex("""[*_`]""")
