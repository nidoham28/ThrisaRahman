package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.SheetSurface

/** Rounded, bordered container shared by the terminal screen's sections. */
@Composable
internal fun TerminalCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SheetSurface)
            .border(1.dp, CardStroke, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) { content() }
}
