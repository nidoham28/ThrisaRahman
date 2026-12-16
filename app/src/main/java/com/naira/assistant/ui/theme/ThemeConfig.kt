package core.design.theme

import androidx.compose.runtime.Immutable

/**
 * User-facing theme settings, passed to [AppTheme].
 *
 * Backgrounds are fixed by design (light #FFFFFF, dark #16161C) and the font is
 * Plus Jakarta Sans, so [mode] is the only knob for now. Add new options here
 * (e.g. a second accent palette) and read them in [AppTheme].
 */
@Immutable
data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.System,
) {
    companion object {
        val Default = ThemeConfig()
    }
}