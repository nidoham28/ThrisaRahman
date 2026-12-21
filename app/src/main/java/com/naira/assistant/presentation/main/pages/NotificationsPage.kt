package com.naira.assistant.presentation.main.pages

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.database.reminder.ReminderItem
import com.naira.assistant.core.database.reminder.ReminderStatus
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.theme.WarningAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NotificationCardSurface = Color(0xFF0D1622)
private val NotificationIconSurface = Color(0xFF10332F)
private val NotificationCardShape = RoundedCornerShape(16.dp)

/**
 * Full-screen notifications view opened from the MainScreen header bell.
 *
 * Shows live upcoming reminders, with a direct path into the schedule.
 */
@Composable
fun NotificationsPage(
    reminders: List<ReminderItem>,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onOpenSchedule: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Night),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = TextHigh,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = "Notifications",
                color = TextHigh,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (reminders.isNotEmpty()) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Aqua.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = reminders.size.toString(),
                        color = Aqua,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
        }

        Text(
            text = when (reminders.size) {
                0 -> "No upcoming reminders"
                1 -> "1 reminder to keep in view"
                else -> "${reminders.size} reminders to keep in view"
            },
            color = TextSoft,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(12.dp))

        if (reminders.isEmpty()) {
            NotificationsEmptyState(
                onOpenSchedule = onOpenSchedule,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(reminders, key = { it.uuid }) { reminder ->
                    NotificationRow(reminder)
                }
                item(key = "open-schedule") {
                    TextButton(
                        onClick = onOpenSchedule,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = Aqua,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open schedule", color = Aqua, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(reminder: ReminderItem) {
    val snoozed = reminder.status == ReminderStatus.SNOOZED
    val triggerMs = if (snoozed && reminder.snoozedUntilMs > 0) reminder.snoozedUntilMs else reminder.nextTriggerMs
    val nowMs = remember(triggerMs, reminder.status) { System.currentTimeMillis() }
    val overdue = !snoozed && triggerMs > 0L && triggerMs < nowMs
    val accent = when {
        overdue -> Danger
        snoozed -> WarningAccent
        else -> Aqua
    }
    val title = reminder.title.ifBlank { "Untitled reminder" }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(NotificationCardShape)
            .background(NotificationCardSurface)
            .border(1.dp, CardStroke.copy(alpha = 0.65f), NotificationCardShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(NotificationIconSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (snoozed) Icons.Outlined.Snooze else Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (reminder.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = reminder.description,
                    color = TextSoft,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (overdue) "Overdue · " else if (snoozed) "Snoozed · " else "",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = formatTriggerTime(triggerMs),
                    color = if (overdue) accent else TextSoft,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun NotificationsEmptyState(
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.4f),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "You're all caught up",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Ask Naira to remind you about something.",
                color = TextSoft,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onOpenSchedule) {
                Text("Open schedule", color = Aqua, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun formatTriggerTime(triggerMs: Long): String {
    if (triggerMs <= 0L) return "No time set"
    return SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(triggerMs))
}
