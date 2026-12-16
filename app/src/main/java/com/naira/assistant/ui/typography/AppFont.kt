package core.design.typography

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.naira.assistant.R

/**
 * Font families + weights of the app.
 *
 * Compose Multiplatform loads fonts from `src/commonMain/composeResources/font/`
 * and `Font(Res.font.x)` is @Composable, so families are @Composable functions
 * (not plain vals like on Android-only).
 */
object AppFont {

    @Composable
    fun plusJakartaSans(): FontFamily = FontFamily(
        Font(R.font.plus_jakarta_sans_light, FontWeight.Light),
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans_semi_bold, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
        Font(R.font.plus_jakarta_sans_extra_bold, FontWeight.ExtraBold),
    )

    /** The family the whole app uses. Swap it here to re-font everything. */
    @Composable
    fun default(): FontFamily = plusJakartaSans()

    // Weights (single place to tune them)
    val Light = FontWeight.Light
    val Regular = FontWeight.Normal
    val Medium = FontWeight.Medium
    val SemiBold = FontWeight.SemiBold
    val Bold = FontWeight.Bold
    val ExtraBold = FontWeight.ExtraBold
}
