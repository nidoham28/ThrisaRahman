package com.naira.assistant.presentation.main.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.naira.assistant.core.theme.Night
import com.nidoham.terminal.ui.TerminalScreen

@Composable
fun TermuxPage(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Night),
    ) {
        TerminalScreen(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            reserveNavigationBarSpace = false,
            reserveStatusBarSpace = false,
            showExtraKeys = true,
        )
    }
}
