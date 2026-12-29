package com.naira.assistant.presentation.terminal.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.sandbox.download.DownloadProgress

/** Characters of the log Compose lays out at once; older text is summarized above. */
private const val DISPLAY_CHAR_LIMIT = 40_000

/**
 * The live output log of installs, package commands and resets, with copy, clear and a follow
 * latch: it scrolls with new output until the user scrolls up, then offers a jump back to the end.
 */
@Composable
internal fun TerminalOutputCard(
    output: String,
    progress: DownloadProgress? = null,
    onClear: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scrollState = rememberScrollState()
    var follow by remember { mutableStateOf(true) }
    var pendingScrollToEnd by remember { mutableStateOf(false) }

    // Pausing the follow latch while the user reads earlier output avoids yanking the viewport.
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress to scrollState.value }
            .collect { (scrolling, value) ->
                if (scrolling) {
                    follow = value >= scrollState.maxValue - 8
                }
            }
    }
    LaunchedEffect(output.length) {
        if (follow && scrollState.maxValue > 0) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    LaunchedEffect(pendingScrollToEnd) {
        if (pendingScrollToEnd) {
            pendingScrollToEnd = false
            follow = true
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    val display = remember(output) { tailForDisplay(output) }
    val hiddenChars = output.length - display.text.length

    TerminalCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Output", color = TextHigh, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                progress?.percent?.let { percent ->
                    Text("$percent%", color = Aqua, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(
                    onClick = {
                        if (output.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(output))
                            Toast.makeText(context, "Output copied", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = output.isNotEmpty(),
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Copy output",
                        tint = if (output.isNotEmpty()) TextSoft else TextSoft.copy(alpha = 0.4f),
                        modifier = Modifier.size(17.dp),
                    )
                }
                if (onClear != null) {
                    IconButton(onClick = onClear, enabled = output.isNotEmpty(), modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear output",
                            tint = TextSoft,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(6.dp))
            TerminalProgress(label = "Working…", progress = progress)
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0A0F18),
            modifier = Modifier.fillMaxWidth().height(220.dp),
        ) {
            SelectionContainer(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(10.dp),
            ) {
                Text(
                    text = display.text,
                    color = TextHigh,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        if (hiddenChars > 0 || !follow) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (hiddenChars > 0) "Showing the latest ${formatByteCount(display.text.length.toLong())} of " +
                        "${formatByteCount(output.length.toLong())} (copy copies all)"
                    else "",
                    color = TextSoft,
                    fontSize = 11.sp,
                )
                if (!follow) {
                    TextButton(onClick = { pendingScrollToEnd = true }) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Aqua, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Jump to end", color = Aqua, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private data class DisplayText(val text: String)

/** Keeps the last [DISPLAY_CHAR_LIMIT] characters on a line boundary, marking omitted text. */
private fun tailForDisplay(output: String): DisplayText {
    if (output.length <= DISPLAY_CHAR_LIMIT) return DisplayText(output)
    val cut = output.length - DISPLAY_CHAR_LIMIT
    val lineStart = output.indexOf('\n', cut).takeIf { it >= 0 && it + 1 < output.length }?.plus(1) ?: cut
    var safeStart = lineStart
    if (safeStart < output.length && output[safeStart].isLowSurrogate() && safeStart > 0 && output[safeStart - 1].isHighSurrogate()) {
        safeStart += 1
    }
    return DisplayText("... (earlier output hidden; copy copies the full log) ...\n" + output.substring(safeStart))
}
