package core.design.typography

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Every TextStyle of the app (size, weight, line height, tracking).
 *
 * fontFamily is intentionally NOT set here: in Compose Multiplatform a font family
 * is @Composable, so it is applied once by AppTheme (see [rememberAppTypography]).
 * Text(style = AppTextStyles. Caption) inherits that family from the theme.
 *
 *  - Material 3 type scale  : displayLarge … labelSmall
 *  - [Emphasized]           : same sizes, one weight step heavier (M3 Expressive style)
 *  - Extra app styles       : caption, overline, button
 */
object AppTextStyles {

    private fun style(
        size: Float,
        lineHeight: Float,
        weight: FontWeight,
        letterSpacing: Float = 0f,
    ) = TextStyle(
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = letterSpacing.sp,
    )

    // ───────── Material 3 type scale ─────────
    val displayLarge = style(57f, 64f, AppFont.SemiBold, -0.5f)
    val displayMedium = style(45f, 52f, AppFont.SemiBold, -0.25f)
    val displaySmall = style(36f, 44f, AppFont.SemiBold, 0f)
    val headlineLarge = style(32f, 40f, AppFont.SemiBold, 0f)
    val headlineMedium = style(28f, 36f, AppFont.SemiBold, 0f)
    val headlineSmall = style(24f, 32f, AppFont.SemiBold, 0f)
    val titleLarge = style(22f, 28f, AppFont.SemiBold, 0f)
    val titleMedium = style(16f, 24f, AppFont.SemiBold, 0.15f)
    val titleSmall = style(14f, 20f, AppFont.Medium, 0.1f)
    val bodyLarge = style(16f, 24f, AppFont.Regular, 0.3f)
    val bodyMedium = style(14f, 20f, AppFont.Regular, 0.2f)
    val bodySmall = style(12f, 16f, AppFont.Regular, 0.4f)
    val labelLarge = style(14f, 20f, AppFont.SemiBold, 0.1f)
    val labelMedium = style(12f, 16f, AppFont.Medium, 0.5f)
    val labelSmall = style(11f, 16f, AppFont.Medium, 0.5f)

    // ───────── Emphasized (heavier weight, same metrics) ─────────
    object Emphasized {
        val displayLarge = AppTextStyles.displayLarge.copy(fontWeight = AppFont.Bold)
        val displayMedium = AppTextStyles.displayMedium.copy(fontWeight = AppFont.Bold)
        val displaySmall = AppTextStyles.displaySmall.copy(fontWeight = AppFont.Bold)
        val headlineLarge = AppTextStyles.headlineLarge.copy(fontWeight = AppFont.Bold)
        val headlineMedium = AppTextStyles.headlineMedium.copy(fontWeight = AppFont.Bold)
        val headlineSmall = AppTextStyles.headlineSmall.copy(fontWeight = AppFont.Bold)
        val titleLarge = AppTextStyles.titleLarge.copy(fontWeight = AppFont.Bold)
        val titleMedium = AppTextStyles.titleMedium.copy(fontWeight = AppFont.Bold)
        val titleSmall = AppTextStyles.titleSmall.copy(fontWeight = AppFont.SemiBold)
        val bodyLarge = AppTextStyles.bodyLarge.copy(fontWeight = AppFont.Medium)
        val bodyMedium = AppTextStyles.bodyMedium.copy(fontWeight = AppFont.Medium)
        val bodySmall = AppTextStyles.bodySmall.copy(fontWeight = AppFont.Medium)
        val labelLarge = AppTextStyles.labelLarge.copy(fontWeight = AppFont.Bold)
        val labelMedium = AppTextStyles.labelMedium.copy(fontWeight = AppFont.SemiBold)
        val labelSmall = AppTextStyles.labelSmall.copy(fontWeight = AppFont.SemiBold)
    }

    // ───────── Extra app styles ─────────
    val caption = style(12f, 16f, AppFont.Regular, 0.4f)
    val overline = style(10f, 16f, AppFont.SemiBold, 1.5f)
    val button = style(14f, 20f, AppFont.SemiBold, 0.1f)
}
