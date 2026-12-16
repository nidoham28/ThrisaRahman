package core.design.typography

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Material 3 [Typography] with the app font applied. Used by AppTheme. */
@Composable
fun rememberAppTypography(): Typography {
    val family = AppFont.default()
    return remember(family) {
        Typography(
            displayLarge = AppTextStyles.displayLarge.copy(fontFamily = family),
            displayMedium = AppTextStyles.displayMedium.copy(fontFamily = family),
            displaySmall = AppTextStyles.displaySmall.copy(fontFamily = family),
            headlineLarge = AppTextStyles.headlineLarge.copy(fontFamily = family),
            headlineMedium = AppTextStyles.headlineMedium.copy(fontFamily = family),
            headlineSmall = AppTextStyles.headlineSmall.copy(fontFamily = family),
            titleLarge = AppTextStyles.titleLarge.copy(fontFamily = family),
            titleMedium = AppTextStyles.titleMedium.copy(fontFamily = family),
            titleSmall = AppTextStyles.titleSmall.copy(fontFamily = family),
            bodyLarge = AppTextStyles.bodyLarge.copy(fontFamily = family),
            bodyMedium = AppTextStyles.bodyMedium.copy(fontFamily = family),
            bodySmall = AppTextStyles.bodySmall.copy(fontFamily = family),
            labelLarge = AppTextStyles.labelLarge.copy(fontFamily = family),
            labelMedium = AppTextStyles.labelMedium.copy(fontFamily = family),
            labelSmall = AppTextStyles.labelSmall.copy(fontFamily = family),
        )
    }
}
