package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft

/**
 * Durable background shell jobs started by the assistant (or the user), with their state and a
 * stop action for live ones. A job outlives the chat turn that started it, so this is where the
 * user sees and stops it.
 */
@Composable
internal fun TerminalJobsCard(
    jobs: List<TerminalJobSummary>,
    canManage: Boolean,
    onRefresh: () -> Unit,
    onStop: (String) -> Unit,
) {
    TerminalCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Terminal, contentDescription = null, tint = Aqua, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Background jobs (${jobs.size})",
                    color = TextHigh,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }
            IconButton(onClick = onRefresh, enabled = canManage, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "Refresh jobs",
                    tint = Aqua,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (jobs.isEmpty()) {
            Text(
                "No background shell commands yet. Long-running commands the assistant starts appear here.",
                color = TextSoft,
                fontSize = 12.sp,
            )
            return@TerminalCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            jobs.take(6).forEach { job -> JobRow(job, canManage, onStop) }
        }
    }
}

@Composable
private fun JobRow(
    job: TerminalJobSummary,
    canManage: Boolean,
    onStop: (String) -> Unit,
) {
    val live = TerminalJobList.isLive(job.state)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0D1622))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                job.description.ifBlank { job.command }.lineSequence().firstOrNull().orEmpty(),
                color = TextHigh,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    job.state.replaceFirstChar { it.uppercase() },
                    color = if (live) Aqua else TextSoft,
                    fontSize = 11.sp,
                    fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (job.exitCode != null) {
                    Spacer(Modifier.width(8.dp))
                    Text("exit ${job.exitCode}", color = TextSoft, fontSize = 11.sp)
                }
                if (job.outputBytes > 0L) {
                    Spacer(Modifier.width(8.dp))
                    Text(formatByteCount(job.outputBytes), color = TextSoft, fontSize = 11.sp)
                }
            }
            if (!live && !job.errorMessage.isNullOrBlank()) {
                Text(
                    job.errorMessage.lineSequence().firstOrNull().orEmpty(),
                    color = TextSoft,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (live) {
            TextButton(onClick = { onStop(job.jobId) }, enabled = canManage) {
                Icon(Icons.Outlined.StopCircle, contentDescription = null, tint = Danger, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", color = Danger, fontSize = 12.sp)
            }
        }
    }
}
