package core.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import core.design.color.AppColors
import core.design.typography.rememberAppTypography

/** success / warning / info roles that Material 3 does not ship. */
@Immutable
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

private val LightExtended = AppColors.Palette.Extended.Light.let {
    ExtendedColors(
        success = it.success, onSuccess = it.onSuccess,
        successContainer = it.successContainer, onSuccessContainer = it.onSuccessContainer,
        warning = it.warning, onWarning = it.onWarning,
        warningContainer = it.warningContainer, onWarningContainer = it.onWarningContainer,
        info = it.info, onInfo = it.onInfo,
        infoContainer = it.infoContainer, onInfoContainer = it.onInfoContainer,
    )
}

private val DarkExtended = AppColors.Palette.Extended.Dark.let {
    ExtendedColors(
        success = it.success, onSuccess = it.onSuccess,
        successContainer = it.successContainer, onSuccessContainer = it.onSuccessContainer,
        warning = it.warning, onWarning = it.onWarning,
        warningContainer = it.warningContainer, onWarningContainer = it.onWarningContainer,
        info = it.info, onInfo = it.onInfo,
        infoContainer = it.infoContainer, onInfoContainer = it.onInfoContainer,
    )
}

private val LightScheme: ColorScheme = AppColors.Palette.Light.let {
    lightColorScheme(
        primary = it.primary, onPrimary = it.onPrimary,
        primaryContainer = it.primaryContainer, onPrimaryContainer = it.onPrimaryContainer,
        inversePrimary = it.inversePrimary,
        secondary = it.secondary, onSecondary = it.onSecondary,
        secondaryContainer = it.secondaryContainer, onSecondaryContainer = it.onSecondaryContainer,
        tertiary = it.tertiary, onTertiary = it.onTertiary,
        tertiaryContainer = it.tertiaryContainer, onTertiaryContainer = it.onTertiaryContainer,
        error = it.error, onError = it.onError,
        errorContainer = it.errorContainer, onErrorContainer = it.onErrorContainer,
        background = it.background, onBackground = it.onBackground,
        surface = it.surface, onSurface = it.onSurface,
        surfaceVariant = it.surfaceVariant, onSurfaceVariant = it.onSurfaceVariant,
        surfaceTint = it.surfaceTint,
        inverseSurface = it.inverseSurface, inverseOnSurface = it.inverseOnSurface,
        outline = it.outline, outlineVariant = it.outlineVariant,
        scrim = it.scrim,
        surfaceBright = it.surfaceBright, surfaceDim = it.surfaceDim,
        surfaceContainerLowest = it.surfaceContainerLowest,
        surfaceContainerLow = it.surfaceContainerLow,
        surfaceContainer = it.surfaceContainer,
        surfaceContainerHigh = it.surfaceContainerHigh,
        surfaceContainerHighest = it.surfaceContainerHighest,
    )
}

private val DarkScheme: ColorScheme = AppColors.Palette.Dark.let {
    darkColorScheme(
        primary = it.primary, onPrimary = it.onPrimary,
        primaryContainer = it.primaryContainer, onPrimaryContainer = it.onPrimaryContainer,
        inversePrimary = it.inversePrimary,
        secondary = it.secondary, onSecondary = it.onSecondary,
        secondaryContainer = it.secondaryContainer, onSecondaryContainer = it.onSecondaryContainer,
        tertiary = it.tertiary, onTertiary = it.onTertiary,
        tertiaryContainer = it.tertiaryContainer, onTertiaryContainer = it.onTertiaryContainer,
        error = it.error, onError = it.onError,
        errorContainer = it.errorContainer, onErrorContainer = it.onErrorContainer,
        background = it.background, onBackground = it.onBackground,
        surface = it.surface, onSurface = it.onSurface,
        surfaceVariant = it.surfaceVariant, onSurfaceVariant = it.onSurfaceVariant,
        surfaceTint = it.surfaceTint,
        inverseSurface = it.inverseSurface, inverseOnSurface = it.inverseOnSurface,
        outline = it.outline, outlineVariant = it.outlineVariant,
        scrim = it.scrim,
        surfaceBright = it.surfaceBright, surfaceDim = it.surfaceDim,
        surfaceContainerLowest = it.surfaceContainerLowest,
        surfaceContainerLow = it.surfaceContainerLow,
        surfaceContainer = it.surfaceContainer,
        surfaceContainerHigh = it.surfaceContainerHigh,
        surfaceContainerHighest = it.surfaceContainerHighest,
    )
}

private val LocalExtendedColors = staticCompositionLocalOf { LightExtended }
private val LocalIsDark = staticCompositionLocalOf { false }

/** Access point for theme values beyond [MaterialTheme]. */
object AppTheme {
    /** success / warning / info colours. */
    val extended: ExtendedColors
        @Composable @ReadOnlyComposable get() = LocalExtendedColors.current

    /** True when the dark scheme is active. */
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalIsDark.current
}

/**
 * Root theme of the app: Midnight Indigo colours + Plus Jakarta Sans typography.
 *
 * ```
 * AppTheme(config = ThemeConfig(mode = ThemeMode.System)) { AppNavHost() }
 * ```
 */
@Composable
fun AppTheme(
    config: ThemeConfig = ThemeConfig.Default,
    content: @Composable () -> Unit,
) {
    val dark = config.mode.isDark()
    val typography = rememberAppTypography()
    val colorScheme = if (dark) DarkScheme else LightScheme
    val extended = remember(dark) { if (dark) DarkExtended else LightExtended }

    CompositionLocalProvider(
        LocalExtendedColors provides extended,
        LocalIsDark provides dark,
    ) {
        MaterialTheme(colorScheme = colorScheme, typography = typography) {
            // Paints the fixed background (#FFFFFF / #16161C) and sets content colour.
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}