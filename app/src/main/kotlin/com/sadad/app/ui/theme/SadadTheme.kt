package com.sadad.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit

/**
 * The old palette's fields, now read from the scheme roles by [paletteFor]. Ticket 223 deletes it.
 */
@Immutable
data class SadadPalette(
    val bg: Color,
    val surface: Color,
    val soft: Color,
    val primary: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val warn: Color,
    /**
     * Cards that sit on the page (month metrics, movement rows): white in light, surface in dark.
     */
    val card: Color,
    /** The hero card runs diagonally from [primary] to this. */
    val heroEnd: Color,
    val onHeroMuted: Color,
    /** Debts and the destructive actions. */
    val debt: Color,
    val debtSoft: Color,
    val badge: Color,
    /** «عليه»: the person owes the store. */
    val owes: Color,
    val owesSoft: Color,
    /** «له»: the store holds the person's money. */
    val credit: Color,
    val creditSoft: Color,
) {
  val isDark: Boolean
    get() = bg.luminance() < 0.5f
}

/*
 * The old palette fields read the scheme roles (ticket 218, the expand step; ticket 223 deletes the
 * palette). Screens still draw `Color.White` on `primary` and `onSurface` on `creditSoft`, so those
 * two keep fills that hold that ink: a dark green and a light neutral. docs/ui-theme.md has the map.
 */
internal fun paletteFor(c: ColorScheme, dark: Boolean) =
    SadadPalette(
        bg = c.surface,
        surface = c.surfaceVariant,
        soft = c.surfaceContainerHighest,
        primary = if (dark) c.inversePrimary else c.primary,
        accent = if (dark) c.primary else c.secondary,
        text = c.onSurface,
        muted = c.onSurfaceVariant,
        line = c.outlineVariant,
        warn = c.secondary,
        card = c.surfaceContainerLowest,
        heroEnd = c.primaryContainer,
        onHeroMuted = c.onPrimaryContainer,
        debt = c.error,
        debtSoft = c.errorContainer,
        badge = c.error,
        owes = c.error,
        owesSoft = c.errorContainer,
        credit = c.tertiary,
        creditSoft = c.surfaceContainerHighest,
    )

val LocalSadadPalette = staticCompositionLocalOf { SadadLightPalette }

/** The palette of the current theme, for the brand components the Material roles do not cover. */
@Deprecated(
    "Read MaterialTheme.colorScheme for common roles and sadadBrand for the brand ones; " +
        "the mapping is in docs/ui-theme.md. Ticket 223 removes the last reads."
)
val sadadPalette: SadadPalette
  @Composable get() = LocalSadadPalette.current

/**
 * The brand roles Material 3 has no slot for. Everything else lives in `MaterialTheme.colorScheme`;
 * docs/ui-theme.md maps every palette field to its role.
 */
@Immutable
data class SadadBrand(
    val isDark: Boolean,
    /** Text-weight actions and links: `primary` in light, `secondary` (the accent) in dark. */
    val link: Color,
    /** «عليه»: the person owes the store. */
    val owes: Color,
    val owesSoft: Color,
    /** «له»: the store holds the person's money. */
    val credit: Color,
    val creditSoft: Color,
    /** Debts and the destructive actions. */
    val debt: Color,
    val debtSoft: Color,
    /** The hero card runs diagonally from `heroStart` to `heroEnd`. */
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val badge: Color,
    /** The bottom-bar sync dot: entries wait to sync, or sync is offline or stuck. */
    val syncPending: Color,
    val syncOffline: Color,
)

internal fun brandFor(c: ColorScheme, dark: Boolean) =
    SadadBrand(
        isDark = dark,
        link = c.primary,
        owes = c.error,
        owesSoft = c.errorContainer,
        credit = c.tertiary,
        creditSoft = c.tertiaryContainer,
        debt = c.error,
        debtSoft = c.errorContainer,
        // The hero is flat now: both ends are the container.
        heroStart = c.primaryContainer,
        heroEnd = c.primaryContainer,
        onHero = c.onPrimaryContainer,
        onHeroMuted = c.onPrimaryContainer,
        badge = c.error,
        syncPending = Color(0xFFE0A23A),
        syncOffline = Color(0xFFC13634),
    )

val LocalSadadBrand = staticCompositionLocalOf { brandFor(SadadLightColors, dark = false) }

/** The brand roles of the current theme. */
val sadadBrand: SadadBrand
  @Composable get() = LocalSadadBrand.current

/*
 * The owner's high-contrast green roles (ticket 218; docs/ui-theme.md has every value and ratio).
 * Changes to the canvas prompt: `outlineVariant` is weaker than `outline` (dividers only), and the
 * roles the prompt leaves out (tertiary, onSecondary, surfaceVariant, Lowest, Dim, Bright) are set
 * so no baseline purple shows through. Money: «عليه» error, «له» tertiary, «مسدد» onSurfaceVariant.
 */
val SadadLightColors =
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

val SadadDarkColors =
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

val SadadLightPalette = paletteFor(SadadLightColors, dark = false)
val SadadDarkPalette = paletteFor(SadadDarkColors, dark = true)

private fun TextStyle.tnum() = copy(fontFeatureSettings = "tnum")

/** The stock M3 type scale in the system face, every style in tabular digits. */
val SadadTypography =
    Typography().run {
      Typography(
          displayLarge = displayLarge.tnum(),
          displayMedium = displayMedium.tnum(),
          displaySmall = displaySmall.tnum(),
          headlineLarge = headlineLarge.tnum(),
          headlineMedium = headlineMedium.tnum(),
          headlineSmall = headlineSmall.tnum(),
          titleLarge = titleLarge.tnum(),
          titleMedium = titleMedium.tnum(),
          titleSmall = titleSmall.tnum(),
          bodyLarge = bodyLarge.tnum(),
          bodyMedium = bodyMedium.tnum(),
          bodySmall = bodySmall.tnum(),
          labelLarge = labelLarge.tnum(),
          labelMedium = labelMedium.tnum(),
          labelSmall = labelSmall.tnum(),
          displayLargeEmphasized = displayLargeEmphasized.tnum(),
          displayMediumEmphasized = displayMediumEmphasized.tnum(),
          displaySmallEmphasized = displaySmallEmphasized.tnum(),
          headlineLargeEmphasized = headlineLargeEmphasized.tnum(),
          headlineMediumEmphasized = headlineMediumEmphasized.tnum(),
          headlineSmallEmphasized = headlineSmallEmphasized.tnum(),
          titleLargeEmphasized = titleLargeEmphasized.tnum(),
          titleMediumEmphasized = titleMediumEmphasized.tnum(),
          titleSmallEmphasized = titleSmallEmphasized.tnum(),
          bodyLargeEmphasized = bodyLargeEmphasized.tnum(),
          bodyMediumEmphasized = bodyMediumEmphasized.tnum(),
          bodySmallEmphasized = bodySmallEmphasized.tnum(),
          labelLargeEmphasized = labelLargeEmphasized.tnum(),
          labelMediumEmphasized = labelMediumEmphasized.tnum(),
          labelSmallEmphasized = labelSmallEmphasized.tnum(),
      )
    }

@Composable
fun SadadTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
  val colors = if (dark) SadadDarkColors else SadadLightColors
  CompositionLocalProvider(
      LocalSadadPalette provides if (dark) SadadDarkPalette else SadadLightPalette,
      LocalSadadBrand provides brandFor(colors, dark),
  ) {
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = Shapes(),
        typography = SadadTypography,
    ) {
      // A Text that sets only its size keeps a line height of that size, not bodyLarge's 24sp,
      // which at the largest font is 48dp and overflows the 42dp and 44dp boxes such text sits in.
      val inherited = MaterialTheme.typography.bodyLarge.copy(lineHeight = TextUnit.Unspecified)
      CompositionLocalProvider(LocalTextStyle provides inherited, content = content)
    }
  }
}
