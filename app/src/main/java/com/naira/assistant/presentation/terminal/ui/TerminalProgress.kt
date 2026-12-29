package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.sandbox.download.DownloadProgress

/**
 * A labelled progress bar with a whole-number percentage: "Downloading environment…  42%".
 * Shows "x MB / y MB" under the bar when sizes are known, or an indeterminate bar otherwise.
 */
@Composable
internal fun TerminalProgress(
    label: String,
    progress: DownloadProgress?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Aqua, fontSize = 12.sp)
            val percent = progress?.percent
            if (percent != null) {
                Text("$percent%", color = TextHigh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(6.dp))
        val fraction = progress?.fraction
        if (fraction != null) {
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                color = Aqua,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(color = Aqua, modifier = Modifier.fillMaxWidth())
        }
        val detail = progress?.let { formatTransferProgress(it.downloadedBytes, it.totalBytes) }
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(detail, color = TextSoft, fontSize = 11.sp)
        }
    }
}
