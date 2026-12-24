package com.sadad.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two palettes (ticket 454), light and dark: the default is Theme Builder's standard-contrast
 * scheme (2026-12-20), the classic one the scheme before it. Pinned values and contrast rules.
 */
class ThemeRolesTest {
  private val light = SadadLightColors
  private val dark = SadadDarkColors
  private val schemes =
      mapOf(
          "light" to light,
          "dark" to dark,
          "classic light" to SadadClassicLightColors,
          "classic dark" to SadadClassicDarkColors,
      )

  private fun brand(name: String, c: ColorScheme) =
      brandFor(
          c,
          dark = name.endsWith("dark"),
          if (name.startsWith("classic")) PaletteChoice.CLASSIC else PaletteChoice.DEFAULT,
      )

  @Test
  fun theClassicPaletteKeepsItsValues() {
    with(SadadClassicLightColors) {
      assertEquals(Color(0xFF00391C), primary)
      assertEquals(Color(0xFF12512E), primaryContainer)
      assertEquals(Color(0xFF005B66), tertiary)
      assertEquals(Color(0xFFB3261E), error)
      assertEquals(Color(0xFFF5FBF6), surface)
    }
    with(SadadClassicDarkColors) {
      assertEquals(Color(0xFFC6FED6), primary)
      assertEquals(Color(0xFF96D5A9), primaryContainer)
      assertEquals(Color(0xFF9EE2EC), tertiary)
      assertEquals(Color(0xFFF2B8B5), error)
      assertEquals(Color(0xFF101411), surface)
    }
  }

  @Test
  fun theLightRolesMatchTheSpec() {
    with(light) {
      assertEquals(Color(0xFF2E6A44), primary)
      assertEquals(Color(0xFFFFFFFF), onPrimary)
      assertEquals(Color(0xFFB1F1C1), primaryContainer)
      assertEquals(Color(0xFF11512E), onPrimaryContainer)
      assertEquals(Color(0xFF4F6353), secondary)
      assertEquals(Color(0xFFFFFFFF), onSecondary)
      assertEquals(Color(0xFFD2E8D4), secondaryContainer)
      assertEquals(Color(0xFF384B3C), onSecondaryContainer)
      assertEquals(Color(0xFF3A646F), tertiary)
      assertEquals(Color(0xFFFFFFFF), onTertiary)
      assertEquals(Color(0xFFBEEAF6), tertiaryContainer)
      assertEquals(Color(0xFF214C57), onTertiaryContainer)
      assertEquals(Color(0xFFF6FBF3), background)
      assertEquals(Color(0xFF181D18), onBackground)
      assertEquals(Color(0xFFF6FBF3), surface)
      assertEquals(Color(0xFF181D18), onSurface)
      assertEquals(Color(0xFFDDE5DB), surfaceVariant)
      assertEquals(Color(0xFF414942), onSurfaceVariant)
      assertEquals(Color(0xFFFFFFFF), surfaceContainerLowest)
      assertEquals(Color(0xFFF0F5ED), surfaceContainerLow)
      assertEquals(Color(0xFFEAEFE8), surfaceContainer)
      assertEquals(Color(0xFFE5EAE2), surfaceContainerHigh)
      assertEquals(Color(0xFFDFE4DC), surfaceContainerHighest)
      assertEquals(Color(0xFFF6FBF3), surfaceBright)
      assertEquals(Color(0xFFD7DBD4), surfaceDim)
      assertEquals(Color(0xFF717971), outline)
      assertEquals(Color(0xFFC0C9BF), outlineVariant)
      assertEquals(Color(0xFF2C322D), inverseSurface)
      assertEquals(Color(0xFFEDF2EB), inverseOnSurface)
      assertEquals(Color(0xFF96D5A6), inversePrimary)
      assertEquals(Color(0xFFBA1A1A), error)
      assertEquals(Color(0xFFFFFFFF), onError)
      assertEquals(Color(0xFFFFDAD6), errorContainer)
      assertEquals(Color(0xFF93000A), onErrorContainer)
      assertEquals(Color.Transparent, surfaceTint)
      assertEquals(Color.Black, scrim)
    }
  }

  @Test
  fun theDarkRolesMatchTheSpec() {
    with(dark) {
      assertEquals(Color(0xFF96D5A6), primary)
      assertEquals(Color(0xFF00391C), onPrimary)
      assertEquals(Color(0xFF11512E), primaryContainer)
      assertEquals(Color(0xFFB1F1C1), onPrimaryContainer)
      assertEquals(Color(0xFFB6CCB9), secondary)
      assertEquals(Color(0xFF223527), onSecondary)
      assertEquals(Color(0xFF384B3C), secondaryContainer)
      assertEquals(Color(0xFFD2E8D4), onSecondaryContainer)
      assertEquals(Color(0xFFA2CEDA), tertiary)
      assertEquals(Color(0xFF023640), onTertiary)
      assertEquals(Color(0xFF214C57), tertiaryContainer)
      assertEquals(Color(0xFFBEEAF6), onTertiaryContainer)
      assertEquals(Color(0xFF101510), background)
      assertEquals(Color(0xFFDFE4DC), onBackground)
      assertEquals(Color(0xFF101510), surface)
      assertEquals(Color(0xFFDFE4DC), onSurface)
      assertEquals(Color(0xFF414942), surfaceVariant)
      assertEquals(Color(0xFFC0C9BF), onSurfaceVariant)
      assertEquals(Color(0xFF0A0F0B), surfaceContainerLowest)
      assertEquals(Color(0xFF181D18), surfaceContainerLow)
      assertEquals(Color(0xFF1C211C), surfaceContainer)
      assertEquals(Color(0xFF262B27), surfaceContainerHigh)
      assertEquals(Color(0xFF313631), surfaceContainerHighest)
      assertEquals(Color(0xFF353A35), surfaceBright)
      assertEquals(Color(0xFF101510), surfaceDim)
      assertEquals(Color(0xFF8B938A), outline)
      assertEquals(Color(0xFF414942), outlineVariant)
      assertEquals(Color(0xFFDFE4DC), inverseSurface)
      assertEquals(Color(0xFF2C322D), inverseOnSurface)
      assertEquals(Color(0xFF2E6A44), inversePrimary)
      assertEquals(Color(0xFFFFB4AB), error)
      assertEquals(Color(0xFF690005), onError)
      assertEquals(Color(0xFF93000A), errorContainer)
      assertEquals(Color(0xFFFFDAD6), onErrorContainer)
      assertEquals(Color.Transparent, surfaceTint)
      assertEquals(Color.Black, scrim)
    }
  }

  @Test
  fun theHeroInkIsWhiteInDefaultDarkAndTheContainerInkInClassic() {
    assertEquals(light.onPrimaryContainer, brandFor(light, dark = false).onHero)
    assertEquals(Color.White, brandFor(dark, dark = true).onHero)
    listOf("classic light", "classic dark").forEach {
      val c = schemes.getValue(it)
      assertEquals(it, c.onPrimaryContainer, brand(it, c).onHero)
    }
  }

  @Test
  fun theMoneyRolesAreDistinct() {
    schemes.forEach { (name, c) ->
      val money = setOf(c.error, c.tertiary, c.onSurfaceVariant)
      assertEquals("$name money roles repeat", 3, money.size)
    }
  }

  @Test
  fun bodyTextIsAtLeast7To1OnTheSurfaceAndEveryContainerStep() {
    schemes.forEach { (name, c) ->
      for ((ink, color) in
          listOf("onSurface" to c.onSurface, "onSurfaceVariant" to c.onSurfaceVariant)) {
        for ((step, surface) in surfaces(c)) {
          val ratio = contrast(color, surface)
          assertTrue("$name $ink on $step is $ratio", ratio >= 7f)
        }
      }
    }
  }

  @Test
  fun everyTextColourIsAtLeast4p5To1OnEverySurface() {
    schemes.forEach { (name, c) ->
      val inks =
          mapOf(
              "onSurface" to c.onSurface,
              "onSurfaceVariant" to c.onSurfaceVariant,
              "primary" to c.primary,
              "error" to c.error,
              "tertiary" to c.tertiary,
          )
      val backs =
          surfaces(c) +
              listOf(
                  "background" to c.background,
                  "surfaceBright" to c.surfaceBright,
                  "surfaceDim" to c.surfaceDim,
                  "surfaceVariant" to c.surfaceVariant,
              )
      inks.forEach { (role, ink) ->
        backs.forEach { (step, color) ->
          val ratio = contrast(ink, color)
          assertTrue("$name $role on $step is $ratio", ratio >= 4.5f)
        }
      }
      val hero = contrast(brand(name, c).onHero, c.primaryContainer)
      assertTrue("$name onHero on primaryContainer is $hero", hero >= 4.5f)
    }
  }

  @Test
  fun theOutlineIsAtLeast3To1OnEverySurface() {
    schemes.forEach { (name, c) ->
      surfaces(c).forEach { (step, color) ->
        val ratio = contrast(c.outline, color)
        assertTrue("$name outline on $step is $ratio", ratio >= 3f)
      }
    }
  }

  @Test
  fun theOutlineVariantIsWeakerThanTheOutline() {
    schemes.forEach { (name, c) ->
      assertTrue(name, contrast(c.outlineVariant, c.surface) < contrast(c.outline, c.surface))
    }
  }

  @Test
  fun theSurfaceContainerStepsAreDistinctAndOrdered() {
    schemes.forEach { (name, c) ->
      val lum = steps(c).map { it.second.luminance() }
      assertEquals("$name steps repeat", lum.size, lum.toSet().size)
      val ordered =
          if (name.endsWith("dark")) lum == lum.sorted() else lum == lum.sortedDescending()
      assertTrue("$name steps are out of order: $lum", ordered)
    }
  }

  @Test
  fun theThreeContainersAreDistinct() {
    schemes.forEach { (name, c) ->
      val containers = setOf(c.primaryContainer, c.secondaryContainer, c.tertiaryContainer)
      assertEquals("$name containers repeat", 3, containers.size)
    }
  }

  @Test
  fun everyOnColourPairIsAtLeast4p5To1() {
    schemes.forEach { (name, c) ->
      pairs(c).forEach { (pair, colors) ->
        val ratio = contrast(colors.first, colors.second)
        assertTrue("$name $pair is $ratio", ratio >= 4.5f)
      }
    }
  }

  private fun steps(c: ColorScheme) =
      listOf(
          "surfaceContainerLowest" to c.surfaceContainerLowest,
          "surfaceContainerLow" to c.surfaceContainerLow,
          "surfaceContainer" to c.surfaceContainer,
          "surfaceContainerHigh" to c.surfaceContainerHigh,
          "surfaceContainerHighest" to c.surfaceContainerHighest,
      )

  private fun surfaces(c: ColorScheme) = steps(c) + ("surface" to c.surface)

  private fun pairs(c: ColorScheme) =
      mapOf(
          "onPrimary/primary" to (c.onPrimary to c.primary),
          "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
          "onSecondary/secondary" to (c.onSecondary to c.secondary),
          "onSecondaryContainer/secondaryContainer" to
              (c.onSecondaryContainer to c.secondaryContainer),
          "onTertiary/tertiary" to (c.onTertiary to c.tertiary),
          "onTertiaryContainer/tertiaryContainer" to (c.onTertiaryContainer to c.tertiaryContainer),
          "onError/error" to (c.onError to c.error),
          "onErrorContainer/errorContainer" to (c.onErrorContainer to c.errorContainer),
          "onBackground/background" to (c.onBackground to c.background),
          "onSurfaceVariant/surfaceVariant" to (c.onSurfaceVariant to c.surfaceVariant),
          "inverseOnSurface/inverseSurface" to (c.inverseOnSurface to c.inverseSurface),
          "inversePrimary/inverseSurface" to (c.inversePrimary to c.inverseSurface),
      ) + surfaces(c).map { (step, color) -> "onSurface/$step" to (c.onSurface to color) }

  private fun contrast(a: Color, b: Color): Float {
    val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (hi + 0.05f) / (lo + 0.05f)
  }
}
