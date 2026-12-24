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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/**
 * What Material 3 has no slot for. Everything else lives in `MaterialTheme.colorScheme`
 * (docs/ui-theme.md).
 */
@Immutable
data class SadadBrand(
    val isDark: Boolean,
    /** Ink on the hero: `onPrimaryContainer`, but white in the default palette's dark. */
    val onHero: Color,
    /** The bottom-bar sync dot: entries wait to sync, or sync is offline or stuck. */
    val syncPending: Color,
    val syncOffline: Color,
)

internal fun brandFor(
    c: ColorScheme,
    dark: Boolean,
    palette: PaletteChoice = PaletteChoice.DEFAULT,
) =
    SadadBrand(
        isDark = dark,
        // The classic dark container is pale, so its own ink stays.
        onHero =
            if (dark && palette == PaletteChoice.DEFAULT) Color.White else c.onPrimaryContainer,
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
 * ratio. Money: «دين» error, «رصيد» tertiary, «مسدد» onSurfaceVariant.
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

/** For Home's labels: the Arabic face has no Medium, so the emphasized styles draw it Regular. */
internal fun TextStyle.bold() = copy(fontWeight = FontWeight.Bold)

/** How faded a finished row is drawn: a Contact's settled Debts and Payments (ticket 428). */
internal const val SETTLED_ALPHA = 0.6f

@Composable
fun SadadTheme(
    dark: Boolean = isSystemInDarkTheme(),
    palette: PaletteChoice = LocalPaletteChoice.current,
    content: @Composable () -> Unit,
) {
  val colors =
      when (palette) {
        PaletteChoice.DEFAULT -> if (dark) SadadDarkColors else SadadLightColors
        PaletteChoice.CLASSIC -> if (dark) SadadClassicDarkColors else SadadClassicLightColors
      }
  CompositionLocalProvider(
      LocalSadadBrand provides brandFor(colors, dark, palette),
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
