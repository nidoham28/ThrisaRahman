package core.design.color

import androidx.compose.ui.graphics.Color

/**
 * Midnight Indigo — the ONE file that declares every colour of the app.
 *
 *  - [Palette]  : named tonal palettes (tone0 … tone100)
 *  - [core.design.color.AppColors.Palette.Extended.Light]    : Material 3 light colour roles
 *  - [core.design.color.AppColors.Palette.Dark]     : Material 3 dark colour roles
 *  - [core.design.color.AppColors.Palette.Extended] : success / warning / info (not part of Material 3)
 *
 * Backgrounds are fixed by design: light #FFFFFF, dark #16161C.
 */
object AppColors {

    val LightBackground = Color(0xFFFFFFFF)
    val DarkBackground = Color(0xFF16161C)

    /** Named tonal palettes. */
    object Palette {
        /** primary */
        object Indigo {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF04006D)
            val tone20 = Color(0xFF0F08A5)
            val tone30 = Color(0xFF2E30B9)
            val tone40 = Color(0xFF484CD2)
            val tone50 = Color(0xFF6267EC)
            val tone60 = Color(0xFF7E84FF)
            val tone70 = Color(0xFF9FA3FF)
            val tone80 = Color(0xFFC0C1FF)
            val tone90 = Color(0xFFE1E0FF)
            val tone95 = Color(0xFFF1EFFF)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** secondary */
        object Lavender {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF191A2D)
            val tone20 = Color(0xFF2E2F43)
            val tone30 = Color(0xFF44455A)
            val tone40 = Color(0xFF5C5C73)
            val tone50 = Color(0xFF75758D)
            val tone60 = Color(0xFF8F8FA7)
            val tone70 = Color(0xFFAAA9C2)
            val tone80 = Color(0xFFC5C4DE)
            val tone90 = Color(0xFFE1E0FB)
            val tone95 = Color(0xFFF1EFFF)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** tertiary */
        object Orchid {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF320739)
            val tone20 = Color(0xFF4A1F50)
            val tone30 = Color(0xFF633568)
            val tone40 = Color(0xFF7D4D81)
            val tone50 = Color(0xFF98659B)
            val tone60 = Color(0xFFB47FB6)
            val tone70 = Color(0xFFD099D2)
            val tone80 = Color(0xFFEDB3EF)
            val tone90 = Color(0xFFFFD6FD)
            val tone95 = Color(0xFFFFEBFB)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** error */
        object Crimson {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF410002)
            val tone20 = Color(0xFF690005)
            val tone30 = Color(0xFF93000A)
            val tone40 = Color(0xFFBA1A1A)
            val tone50 = Color(0xFFDE3730)
            val tone60 = Color(0xFFFF5449)
            val tone70 = Color(0xFFFF897D)
            val tone80 = Color(0xFFFFB4AB)
            val tone90 = Color(0xFFFFDAD6)
            val tone95 = Color(0xFFFFEDEA)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** neutral */
        object Ink {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF1B1B1F)
            val tone20 = Color(0xFF313034)
            val tone30 = Color(0xFF47464A)
            val tone40 = Color(0xFF5F5E62)
            val tone50 = Color(0xFF78767A)
            val tone60 = Color(0xFF929094)
            val tone70 = Color(0xFFADAAAF)
            val tone80 = Color(0xFFC8C5CA)
            val tone90 = Color(0xFFE5E1E6)
            val tone95 = Color(0xFFF3EFF4)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** neutral variant */
        object Mist {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF1B1B24)
            val tone20 = Color(0xFF303039)
            val tone30 = Color(0xFF464650)
            val tone40 = Color(0xFF5E5D68)
            val tone50 = Color(0xFF777681)
            val tone60 = Color(0xFF918F9B)
            val tone70 = Color(0xFFACAAB6)
            val tone80 = Color(0xFFC7C5D1)
            val tone90 = Color(0xFFE3E1EE)
            val tone95 = Color(0xFFF2EFFC)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** success */
        object Emerald {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF00210A)
            val tone20 = Color(0xFF003916)
            val tone30 = Color(0xFF005323)
            val tone40 = Color(0xFF126D34)
            val tone50 = Color(0xFF33874A)
            val tone60 = Color(0xFF4FA162)
            val tone70 = Color(0xFF69BD7A)
            val tone80 = Color(0xFF84D994)
            val tone90 = Color(0xFFA0F6AE)
            val tone95 = Color(0xFFC5FFCA)
            val tone99 = Color(0xFFF6FFF2)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** warning */
        object Amber {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF281900)
            val tone20 = Color(0xFF432C00)
            val tone30 = Color(0xFF604100)
            val tone40 = Color(0xFF7F5600)
            val tone50 = Color(0xFF9F6D00)
            val tone60 = Color(0xFFC18500)
            val tone70 = Color(0xFFE09F1F)
            val tone80 = Color(0xFFFFBA3E)
            val tone90 = Color(0xFFFFDEAE)
            val tone95 = Color(0xFFFFEEDA)
            val tone99 = Color(0xFFFFFBFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** info */
        object Azure {
            val tone0 = Color(0xFF000000)
            val tone10 = Color(0xFF001E2E)
            val tone20 = Color(0xFF00344D)
            val tone30 = Color(0xFF004C6D)
            val tone40 = Color(0xFF006590)
            val tone50 = Color(0xFF007FB4)
            val tone60 = Color(0xFF2699D4)
            val tone70 = Color(0xFF4DB4F1)
            val tone80 = Color(0xFF88CEFF)
            val tone90 = Color(0xFFC8E6FF)
            val tone95 = Color(0xFFE5F2FF)
            val tone99 = Color(0xFFFBFCFF)
            val tone100 = Color(0xFFFFFFFF)
        }

        /** Material 3 light colour roles. */
        object Light {
            val primary = Palette.Indigo.tone40
            val onPrimary = Palette.Indigo.tone100
            val primaryContainer = Palette.Indigo.tone90
            val onPrimaryContainer = Palette.Indigo.tone10
            val inversePrimary = Palette.Indigo.tone80
            val secondary = Palette.Lavender.tone40
            val onSecondary = Palette.Lavender.tone100
            val secondaryContainer = Palette.Lavender.tone90
            val onSecondaryContainer = Palette.Lavender.tone10
            val tertiary = Palette.Orchid.tone40
            val onTertiary = Palette.Orchid.tone100
            val tertiaryContainer = Palette.Orchid.tone90
            val onTertiaryContainer = Palette.Orchid.tone10
            val error = Palette.Crimson.tone40
            val onError = Palette.Crimson.tone100
            val errorContainer = Palette.Crimson.tone90
            val onErrorContainer = Palette.Crimson.tone10
            val background = AppColors.LightBackground
            val onBackground = Palette.Ink.tone10
            val surface = AppColors.LightBackground
            val onSurface = Palette.Ink.tone10
            val surfaceVariant = Palette.Mist.tone90
            val onSurfaceVariant = Palette.Mist.tone30
            val surfaceTint = Palette.Indigo.tone40
            val outline = Palette.Mist.tone50
            val outlineVariant = Palette.Mist.tone80
            val scrim = Palette.Ink.tone0
            val inverseSurface = Palette.Ink.tone20
            val inverseOnSurface = Palette.Ink.tone95
            val surfaceDim = Palette.Ink.tone90
            val surfaceBright = Palette.Ink.tone100
            val surfaceContainerLowest = Color(0xFFFFFFFF)
            val surfaceContainerLow = Color(0xFFFAFAFE)
            val surfaceContainer = Color(0xFFF6F6FD)
            val surfaceContainerHigh = Color(0xFFF2F2FC)
            val surfaceContainerHighest = Color(0xFFEFEFFB)
            val primaryFixed = Palette.Indigo.tone90
            val primaryFixedDim = Palette.Indigo.tone80
            val onPrimaryFixed = Palette.Indigo.tone10
            val onPrimaryFixedVariant = Palette.Indigo.tone30
            val secondaryFixed = Palette.Lavender.tone90
            val secondaryFixedDim = Palette.Lavender.tone80
            val onSecondaryFixed = Palette.Lavender.tone10
            val onSecondaryFixedVariant = Palette.Lavender.tone30
            val tertiaryFixed = Palette.Orchid.tone90
            val tertiaryFixedDim = Palette.Orchid.tone80
            val onTertiaryFixed = Palette.Orchid.tone10
            val onTertiaryFixedVariant = Palette.Orchid.tone30
        }

        /** Material 3 dark colour roles. */
        object Dark {
            val primary = Palette.Indigo.tone80
            val onPrimary = Palette.Indigo.tone20
            val primaryContainer = Palette.Indigo.tone30
            val onPrimaryContainer = Palette.Indigo.tone90
            val inversePrimary = Palette.Indigo.tone40
            val secondary = Palette.Lavender.tone80
            val onSecondary = Palette.Lavender.tone20
            val secondaryContainer = Palette.Lavender.tone30
            val onSecondaryContainer = Palette.Lavender.tone90
            val tertiary = Palette.Orchid.tone80
            val onTertiary = Palette.Orchid.tone20
            val tertiaryContainer = Palette.Orchid.tone30
            val onTertiaryContainer = Palette.Orchid.tone90
            val error = Palette.Crimson.tone80
            val onError = Palette.Crimson.tone20
            val errorContainer = Palette.Crimson.tone30
            val onErrorContainer = Palette.Crimson.tone90
            val background = AppColors.DarkBackground
            val onBackground = Palette.Ink.tone90
            val surface = AppColors.DarkBackground
            val onSurface = Palette.Ink.tone90
            val surfaceVariant = Palette.Mist.tone30
            val onSurfaceVariant = Palette.Mist.tone80
            val surfaceTint = Palette.Indigo.tone80
            val outline = Palette.Mist.tone60
            val outlineVariant = Palette.Mist.tone30
            val scrim = Palette.Ink.tone0
            val inverseSurface = Palette.Ink.tone90
            val inverseOnSurface = Palette.Ink.tone20
            val surfaceDim = AppColors.DarkBackground
            val surfaceBright = Color(0xFF333343)
            val surfaceContainerLowest = Color(0xFF0E0E12)
            val surfaceContainerLow = Color(0xFF1D1D25)
            val surfaceContainer = Color(0xFF22222C)
            val surfaceContainerHigh = Color(0xFF272733)
            val surfaceContainerHighest = Color(0xFF2C2C3A)
            val primaryFixed = Palette.Indigo.tone90
            val primaryFixedDim = Palette.Indigo.tone80
            val onPrimaryFixed = Palette.Indigo.tone10
            val onPrimaryFixedVariant = Palette.Indigo.tone30
            val secondaryFixed = Palette.Lavender.tone90
            val secondaryFixedDim = Palette.Lavender.tone80
            val onSecondaryFixed = Palette.Lavender.tone10
            val onSecondaryFixedVariant = Palette.Lavender.tone30
            val tertiaryFixed = Palette.Orchid.tone90
            val tertiaryFixedDim = Palette.Orchid.tone80
            val onTertiaryFixed = Palette.Orchid.tone10
            val onTertiaryFixedVariant = Palette.Orchid.tone30
        }

        /** Semantic colours Material 3 does not ship. */
        object Extended {
            object Light {
                val success = Palette.Emerald.tone40
                val onSuccess = Palette.Emerald.tone100
                val successContainer = Palette.Emerald.tone90
                val onSuccessContainer = Palette.Emerald.tone10
                val warning = Palette.Amber.tone40
                val onWarning = Palette.Amber.tone100
                val warningContainer = Palette.Amber.tone90
                val onWarningContainer = Palette.Amber.tone10
                val info = Palette.Azure.tone40
                val onInfo = Palette.Azure.tone100
                val infoContainer = Palette.Azure.tone90
                val onInfoContainer = Palette.Azure.tone10
            }

            object Dark {
                val success = Palette.Emerald.tone80
                val onSuccess = Palette.Emerald.tone20
                val successContainer = Palette.Emerald.tone30
                val onSuccessContainer = Palette.Emerald.tone90
                val warning = Palette.Amber.tone80
                val onWarning = Palette.Amber.tone20
                val warningContainer = Palette.Amber.tone30
                val onWarningContainer = Palette.Amber.tone90
                val info = Palette.Azure.tone80
                val onInfo = Palette.Azure.tone20
                val infoContainer = Palette.Azure.tone30
                val onInfoContainer = Palette.Azure.tone90
            }
        }
    }
}