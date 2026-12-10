package com.naira.assistant.presentation.main.pages

import android.util.Log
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naira.assistant.core.database.chat.ChatSession
import com.naira.assistant.core.database.chat.SqliteChatDatabase
import com.naira.assistant.core.sync.SupabaseChatHistoryStore
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val RecentCardSurface = Color(0xFF0D1622)
private val RecentAvatarSurface = Color(0xFF10332F)

/**
 * Saved conversations, newest first.
 *
 * Rendered as a bottom-navigation page inside [com.naira.assistant.presentation.main.MainScreen],
 * so it must not apply window insets — the Scaffold already owns those.
 */
@Composable
fun RecentPage(
    modifier: Modifier = Modifier,
    onOpenSession: (String) -> Unit = {},
) {
    val appContext = LocalContext.current.applicationContext
    val repository = remember(appContext) { SqliteChatDatabase.getInstance(appContext) }
    val cloudHistory = remember { SupabaseChatHistoryStore() }
    val scope = rememberCoroutineScope()
    val sessions by repository.observeSessions().collectAsStateWithLifecycle()
    var sessionToDelete by remember { mutableStateOf<ChatSession?>(null) }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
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
                Text(
                    text = if (sessions.size == 1) "1 chat" else "${sessions.size} chats",
                    color = TextSoft,
                    fontSize = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (sessions.isEmpty()) {
            EmptyRecentState(Modifier.fillMaxWidth().weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(sessions, key = { it.id }) { session ->
                    RecentRow(
                        session = session,
                        onClick = { onOpenSession(session.id) },
                        onDelete = { sessionToDelete = session },
                    )
                }
            }
        }
    }

    sessionToDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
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
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        sessionToDelete = null
                        scope.launch {
                            try {
                                repository.deleteSession(session.id)
                                cloudHistory.delete(session.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (error: Exception) {
                                // The local delete may have completed before cloud deletion failed.
                                Log.e(
                                    "RecentPage",
                                    "Couldn't delete chat history (${error.javaClass.simpleName})",
                                )
                            }
                        }
                    },
                ) {
                    Text("Delete", color = Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun RecentRow(
    session: ChatSession,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RecentCardSurface)
            .border(1.dp, CardStroke.copy(alpha = 0.7f), shape)
            // `clickable` with an explicit Role so TalkBack announces the row as
            // a button; the trailing IconButton stays independently focusable.
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(RecentAvatarSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null, // decorative: the row text names the chat
                tint = Aqua,
                modifier = Modifier.size(20.dp),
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
            Spacer(Modifier.height(2.dp))
            Text(
                text = session.preview,
                color = TextSoft,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete chat: ${session.title}",
                tint = TextSoft,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyRecentState(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.4f),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "No recent chats",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your saved conversations will appear here",
                color = TextSoft,
                fontSize = 14.sp,
            )
        }
    }
}
