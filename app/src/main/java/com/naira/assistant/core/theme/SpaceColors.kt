package com.naira.assistant.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Palette used by the animated space backdrop (`SpaceContainer`).
 *
 * Every value comes from the existing Midnight Indigo tokens so the backdrop
 * stays inside the app's dark identity instead of introducing a second one.
 */
@Immutable
data class SpaceColors(
    val deepSpace: Color = Night,
    val midSpace: Color = Color(0xFF0A1022),
    val horizon: Color = Color(0xFF181236),
    val nebulaTeal: Color = Color(0xFF0E2E3E),
    val nebulaViolet: Color = Color(0xFF1B1440),
    val starCool: Color = TextHigh,
    val starLilac: Color = Lilac,
    val starAqua: Color = Aqua,
    val cometCore: Color = Color(0xFFEFFFFF),
    val cometGlow: Color = Aqua,
    val cometTail: Color = Lilac,
)

val DefaultSpaceColors = SpaceColors()
