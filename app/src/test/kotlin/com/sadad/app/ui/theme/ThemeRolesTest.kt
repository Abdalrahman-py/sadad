package com.sadad.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The high-contrast green roles of ticket 218, light and dark: pinned values and contrast rules.
 */
class ThemeRolesTest {
  private val light = SadadLightColors
  private val dark = SadadDarkColors
  private val schemes = mapOf("light" to light, "dark" to dark)

  @Test
  fun theLightRolesMatchTheSpec() {
    with(light) {
      assertEquals(Color(0xFF00391C), primary)
      assertEquals(Color(0xFFFEFFFE), onPrimary)
      assertEquals(Color(0xFF12512E), primaryContainer)
      assertEquals(Color(0xFFFEFFFE), onPrimaryContainer)
      assertEquals(Color(0xFF243429), secondary)
      assertEquals(Color(0xFFFEFFFE), onSecondary)
      assertEquals(Color(0xFF3A4B3F), secondaryContainer)
      assertEquals(Color(0xFFFEFFFE), onSecondaryContainer)
      assertEquals(Color(0xFF005B66), tertiary)
      assertEquals(Color(0xFFFFFFFF), onTertiary)
      assertEquals(Color(0xFF1E4D54), tertiaryContainer)
      assertEquals(Color(0xFFFEFFFF), onTertiaryContainer)
      assertEquals(Color(0xFFF5FBF6), background)
      assertEquals(Color(0xFF000000), onBackground)
      assertEquals(Color(0xFFF5FBF6), surface)
      assertEquals(Color(0xFF000000), onSurface)
      assertEquals(Color(0xFFDEE4E0), surfaceVariant)
      assertEquals(Color(0xFF141E17), onSurfaceVariant)
      assertEquals(Color(0xFFFFFFFF), surfaceContainerLowest)
      assertEquals(Color(0xFFEFF5F1), surfaceContainerLow)
      assertEquals(Color(0xFFEAEFEB), surfaceContainer)
      assertEquals(Color(0xFFE4EAE5), surfaceContainerHigh)
      assertEquals(Color(0xFFDEE4E0), surfaceContainerHighest)
      assertEquals(Color(0xFFF5FBF6), surfaceBright)
      assertEquals(Color(0xFFD6DBD7), surfaceDim)
      assertEquals(Color(0xFF28332B), outline)
      assertEquals(Color(0xFFBFC9C2), outlineVariant)
      assertEquals(Color(0xFF2D312E), inverseSurface)
      assertEquals(Color(0xFFECF2EE), inverseOnSurface)
      assertEquals(Color(0xFF96D5A9), inversePrimary)
      assertEquals(Color(0xFFB3261E), error)
      assertEquals(Color(0xFFFFFFFF), onError)
      assertEquals(Color(0xFFF9DEDC), errorContainer)
      assertEquals(Color(0xFF410E0B), onErrorContainer)
      assertEquals(Color.Transparent, surfaceTint)
      assertEquals(Color.Black, scrim)
    }
  }

  @Test
  fun theDarkRolesMatchTheSpec() {
    with(dark) {
      assertEquals(Color(0xFFC6FED6), primary)
      assertEquals(Color(0xFF000000), onPrimary)
      assertEquals(Color(0xFF96D5A9), primaryContainer)
      assertEquals(Color(0xFF000000), onPrimaryContainer)
      assertEquals(Color(0xFFE1F6E7), secondary)
      assertEquals(Color(0xFF000000), onSecondary)
      assertEquals(Color(0xFFB7CBBD), secondaryContainer)
      assertEquals(Color(0xFF000000), onSecondaryContainer)
      assertEquals(Color(0xFF9EE2EC), tertiary)
      assertEquals(Color(0xFF000000), onTertiary)
      assertEquals(Color(0xFF9FCFD6), tertiaryContainer)
      assertEquals(Color(0xFF000000), onTertiaryContainer)
      assertEquals(Color(0xFF101411), background)
      assertEquals(Color(0xFFFEFFFE), onBackground)
      assertEquals(Color(0xFF101411), surface)
      assertEquals(Color(0xFFFEFFFE), onSurface)
      assertEquals(Color(0xFF313633), surfaceVariant)
      assertEquals(Color(0xFFE7F4EA), onSurfaceVariant)
      assertEquals(Color(0xFF0B0F0C), surfaceContainerLowest)
      assertEquals(Color(0xFF181C1A), surfaceContainerLow)
      assertEquals(Color(0xFF1C211E), surfaceContainer)
      assertEquals(Color(0xFF272B28), surfaceContainerHigh)
      assertEquals(Color(0xFF313633), surfaceContainerHighest)
      assertEquals(Color(0xFF363A37), surfaceBright)
      assertEquals(Color(0xFF101411), surfaceDim)
      assertEquals(Color(0xFFD8E6DC), outline)
      assertEquals(Color(0xFF414943), outlineVariant)
      assertEquals(Color(0xFFDEE4E0), inverseSurface)
      assertEquals(Color(0xFF2D312E), inverseOnSurface)
      assertEquals(Color(0xFF2E6A45), inversePrimary)
      assertEquals(Color(0xFFF2B8B5), error)
      assertEquals(Color(0xFF601410), onError)
      assertEquals(Color(0xFF8C1D18), errorContainer)
      assertEquals(Color(0xFFF9DEDC), onErrorContainer)
      assertEquals(Color.Transparent, surfaceTint)
      assertEquals(Color.Black, scrim)
    }
  }

  @Test
  fun theBrandMoneyRolesAreTheSchemeRoles() {
    schemes.forEach { (name, c) ->
      with(brandFor(c, dark = name == "dark")) {
        assertEquals(name, c.error, owes)
        assertEquals(name, c.errorContainer, owesSoft)
        assertEquals(name, c.error, debt)
        assertEquals(name, c.errorContainer, debtSoft)
        assertEquals(name, c.tertiary, credit)
        assertEquals(name, c.tertiaryContainer, creditSoft)
        assertEquals(name, c.primary, link)
        assertEquals(name, c.primaryContainer, heroStart)
        assertEquals(name, c.onPrimaryContainer, onHero)
      }
    }
  }

  @Test
  fun thePaletteMoneyFieldsAreTheSchemeRoles() {
    listOf(SadadLightPalette to light, SadadDarkPalette to dark).forEach { (p, c) ->
      assertEquals(c.error, p.owes)
      assertEquals(c.errorContainer, p.owesSoft)
      assertEquals(c.error, p.debt)
      assertEquals(c.tertiary, p.credit)
      assertEquals(c.onSurfaceVariant, p.muted)
      assertEquals(c.surface, p.bg)
      assertEquals(c.onSurface, p.text)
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
  fun theMoneyTextIsAtLeast4p5To1OnEverySurface() {
    schemes.forEach { (name, c) ->
      val money =
          mapOf(
              "error" to c.error,
              "tertiary" to c.tertiary,
              "onSurfaceVariant" to c.onSurfaceVariant,
          )
      money.forEach { (role, ink) ->
        surfaces(c).forEach { (step, color) ->
          val ratio = contrast(ink, color)
          assertTrue("$name $role on $step is $ratio", ratio >= 4.5f)
        }
      }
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
      val ordered = if (name == "dark") lum == lum.sorted() else lum == lum.sortedDescending()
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
