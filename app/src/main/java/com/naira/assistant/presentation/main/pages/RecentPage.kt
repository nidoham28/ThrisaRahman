package com.naira.assistant.presentation.main.pages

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.database.chat.ChatSession
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RecentCardSurface = Color(0xFF0D1622)
private val RecentIconSurface = Color(0xFF10332F)
private val RecentCardShape = RoundedCornerShape(16.dp)

/**
 * Bottom-navigation Recent tab: persisted conversation history.
 *
 * Tapping a conversation restores it into the Chat tab; deleting removes both
 * the local row and the cloud mirror.
 */
@Composable
fun RecentPage(
    sessions: List<ChatSession>,
    modifier: Modifier = Modifier,
    onOpenSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<ChatSession?>(null) }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent",
                color = TextHigh,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (sessions.isNotEmpty()) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Aqua.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = sessions.size.toString(),
                        color = Aqua,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Text(
            text = if (sessions.isEmpty()) {
                "Your conversations will appear here"
            } else {
                "${sessions.size} saved conversation${if (sessions.size == 1) "" else "s"}"
            },
            color = TextSoft,
            fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 12.dp),
        )

        if (sessions.isEmpty()) {
            RecentEmptyState(Modifier.fillMaxWidth().weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sessions, key = { it.id }) { session ->
                    RecentSessionCard(
                        session = session,
                        onClick = { onOpenSession(session.id) },
                        onDelete = { pendingDelete = session },
                    )
                }
            }
        }
    }

    pendingDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = RecentCardSurface,
            title = {
                Text(
                    text = "Delete this chat?",
                    color = TextHigh,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = session.title,
                    color = TextSoft,
                    fontSize = 14.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteSession(session.id)
                    },
                ) {
                    Text("Delete", color = Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun RecentSessionCard(
    session: ChatSession,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RecentCardShape)
            .background(RecentCardSurface)
            .border(1.dp, CardStroke.copy(alpha = 0.65f), RecentCardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(RecentIconSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = session.title,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (session.preview.isNotBlank() && session.preview != session.title) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = session.preview,
                    color = TextSoft,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${session.messageCount} message${if (session.messageCount == 1) "" else "s"} · ${formatSessionTime(session.updatedAt)}",
                color = TextSoft.copy(alpha = 0.85f),
                fontSize = 12.sp,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete ${session.title}",
                tint = TextSoft,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecentEmptyState(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.4f),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "No recent chats yet",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Start a chat and it will show up here.",
                color = TextSoft,
                fontSize = 14.sp,
            )
        }
    }
}

private fun formatSessionTime(updatedAt: Long): String {
    if (updatedAt <= 0L) return "Unknown time"
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(updatedAt))
}
