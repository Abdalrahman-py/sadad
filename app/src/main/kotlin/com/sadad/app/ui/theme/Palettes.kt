package com.sadad.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour choice in Settings (ticket 454); device-local, beside the light/dark choice. */
enum class PaletteChoice(val key: String) {
  DEFAULT("default"),
  CLASSIC("classic"),
}

/** `MainActivity` provides the saved choice; every [SadadTheme] under it follows. */
val LocalPaletteChoice = staticCompositionLocalOf { PaletteChoice.DEFAULT }

/*
 * The classic palette: the high-contrast green roles the app drew before Theme Builder's
 * standard-contrast schemes replaced them, value for value.
 */
val SadadClassicLightColors =
    lightColorScheme(
        primary = Color(0xFF00391C),
        onPrimary = Color(0xFFFEFFFE),
        primaryContainer = Color(0xFF12512E),
        onPrimaryContainer = Color(0xFFFEFFFE),
        inversePrimary = Color(0xFF96D5A9),
        secondary = Color(0xFF243429),
        onSecondary = Color(0xFFFEFFFE),
        secondaryContainer = Color(0xFF3A4B3F),
        onSecondaryContainer = Color(0xFFFEFFFE),
        tertiary = Color(0xFF005B66),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFF1E4D54),
        onTertiaryContainer = Color(0xFFFEFFFF),
        background = Color(0xFFF5FBF6),
        onBackground = Color.Black,
        surface = Color(0xFFF5FBF6),
        onSurface = Color.Black,
        surfaceVariant = Color(0xFFDEE4E0),
        onSurfaceVariant = Color(0xFF141E17),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFF2D312E),
        inverseOnSurface = Color(0xFFECF2EE),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        outline = Color(0xFF28332B),
        outlineVariant = Color(0xFFBFC9C2),
        scrim = Color.Black,
        surfaceBright = Color(0xFFF5FBF6),
        surfaceContainer = Color(0xFFEAEFEB),
        surfaceContainerHigh = Color(0xFFE4EAE5),
        surfaceContainerHighest = Color(0xFFDEE4E0),
        surfaceContainerLow = Color(0xFFEFF5F1),
        surfaceContainerLowest = Color.White,
        surfaceDim = Color(0xFFD6DBD7),
    )

val SadadClassicDarkColors =
    darkColorScheme(
        primary = Color(0xFFC6FED6),
        onPrimary = Color.Black,
        primaryContainer = Color(0xFF96D5A9),
        onPrimaryContainer = Color.Black,
        inversePrimary = Color(0xFF2E6A45),
        secondary = Color(0xFFE1F6E7),
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFFB7CBBD),
        onSecondaryContainer = Color.Black,
        tertiary = Color(0xFF9EE2EC),
        onTertiary = Color.Black,
        tertiaryContainer = Color(0xFF9FCFD6),
        onTertiaryContainer = Color.Black,
        background = Color(0xFF101411),
        onBackground = Color(0xFFFEFFFE),
        surface = Color(0xFF101411),
        onSurface = Color(0xFFFEFFFE),
        surfaceVariant = Color(0xFF313633),
        onSurfaceVariant = Color(0xFFE7F4EA),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFDEE4E0),
        inverseOnSurface = Color(0xFF2D312E),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
        outline = Color(0xFFD8E6DC),
        outlineVariant = Color(0xFF414943),
        scrim = Color.Black,
        surfaceBright = Color(0xFF363A37),
        surfaceContainer = Color(0xFF1C211E),
        surfaceContainerHigh = Color(0xFF272B28),
        surfaceContainerHighest = Color(0xFF313633),
        surfaceContainerLow = Color(0xFF181C1A),
        surfaceContainerLowest = Color(0xFF0B0F0C),
        surfaceDim = Color(0xFF101411),
    )
