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
        // Dark's onPrimaryContainer is a pale green; the hero's money reads stronger in white.
        onHero = if (dark) Color.White else c.onPrimaryContainer,
        onHeroMuted = if (dark) Color.White else c.onPrimaryContainer,
        badge = c.error,
        syncPending = Color(0xFFE0A23A),
        syncOffline = Color(0xFFC13634),
    )

val LocalSadadBrand = staticCompositionLocalOf { brandFor(SadadLightColors, dark = false) }

/** The brand roles of the current theme. */
val sadadBrand: SadadBrand
  @Composable get() = LocalSadadBrand.current

/*
 * Light and dark are Material Theme Builder's standard-contrast schemes from the Sadad greens
 * (source `#12512E`, tertiary `#005B66`), chosen 2026-12-20; docs/ui-theme.md has every value and
 * ratio. Money: «عليه» error, «له» tertiary, «مسدد» onSurfaceVariant.
 */
val SadadLightColors =
    lightColorScheme(
        primary = Color(0xFF2E6A44),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB1F1C1),
        onPrimaryContainer = Color(0xFF11512E),
        inversePrimary = Color(0xFF96D5A6),
        secondary = Color(0xFF4F6353),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD2E8D4),
        onSecondaryContainer = Color(0xFF384B3C),
        tertiary = Color(0xFF3A646F),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFBEEAF6),
        onTertiaryContainer = Color(0xFF214C57),
        background = Color(0xFFF6FBF3),
        onBackground = Color(0xFF181D18),
        surface = Color(0xFFF6FBF3),
        onSurface = Color(0xFF181D18),
        surfaceVariant = Color(0xFFDDE5DB),
        onSurfaceVariant = Color(0xFF414942),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFF2C322D),
        inverseOnSurface = Color(0xFFEDF2EB),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        outline = Color(0xFF717971),
        outlineVariant = Color(0xFFC0C9BF),
        scrim = Color.Black,
        surfaceBright = Color(0xFFF6FBF3),
        surfaceContainer = Color(0xFFEAEFE8),
        surfaceContainerHigh = Color(0xFFE5EAE2),
        surfaceContainerHighest = Color(0xFFDFE4DC),
        surfaceContainerLow = Color(0xFFF0F5ED),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFD7DBD4),
    )

val SadadDarkColors =
    darkColorScheme(
        primary = Color(0xFF96D5A6),
        onPrimary = Color(0xFF00391C),
        primaryContainer = Color(0xFF11512E),
        onPrimaryContainer = Color(0xFFB1F1C1),
        inversePrimary = Color(0xFF2E6A44),
        secondary = Color(0xFFB6CCB9),
        onSecondary = Color(0xFF223527),
        secondaryContainer = Color(0xFF384B3C),
        onSecondaryContainer = Color(0xFFD2E8D4),
        tertiary = Color(0xFFA2CEDA),
        onTertiary = Color(0xFF023640),
        tertiaryContainer = Color(0xFF214C57),
        onTertiaryContainer = Color(0xFFBEEAF6),
        background = Color(0xFF101510),
        onBackground = Color(0xFFDFE4DC),
        surface = Color(0xFF101510),
        onSurface = Color(0xFFDFE4DC),
        surfaceVariant = Color(0xFF414942),
        onSurfaceVariant = Color(0xFFC0C9BF),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFDFE4DC),
        inverseOnSurface = Color(0xFF2C322D),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF8B938A),
        outlineVariant = Color(0xFF414942),
        scrim = Color.Black,
        surfaceBright = Color(0xFF353A35),
        surfaceContainer = Color(0xFF1C211C),
        surfaceContainerHigh = Color(0xFF262B27),
        surfaceContainerHighest = Color(0xFF313631),
        surfaceContainerLow = Color(0xFF181D18),
        surfaceContainerLowest = Color(0xFF0A0F0B),
        surfaceDim = Color(0xFF101510),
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
