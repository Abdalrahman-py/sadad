package com.sadad.app.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.sadad.app.ui.theme.LocalPaletteChoice
import com.sadad.app.ui.theme.PaletteChoice
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.app.ui.theme.sadadBrand
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class ThemeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun darkThemeUsesTheDarkScheme() {
    var primary: Color? = null
    compose.setContent { SadadTheme(dark = true) { primary = MaterialTheme.colorScheme.primary } }
    assertEquals(Color(0xFF96D5A6), primary)
  }

  @Test
  @Config(qualifiers = "notnight")
  fun chosenDarkThemeOverridesALightDevice() {
    var dark: Boolean? = null
    compose.setContent { SadadTheme(dark = true) { dark = sadadBrand.isDark } }
    assertEquals(true, dark)
  }

  @Test
  @Config(qualifiers = "night")
  fun chosenLightThemeOverridesADarkDevice() {
    var dark: Boolean? = null
    compose.setContent { SadadTheme(dark = false) { dark = sadadBrand.isDark } }
    assertEquals(false, dark)
  }

  @Test fun switchingThePaletteChangesTheLightSurface() = switching(false, 0xFFF6FBF3, 0xFFF5FBF6)

  @Test fun switchingThePaletteChangesTheDarkSurface() = switching(true, 0xFF101510, 0xFF101411)

  private fun switching(dark: Boolean, byDefault: Long, classic: Long) {
    var palette by mutableStateOf(PaletteChoice.DEFAULT)
    var surface: Color? = null
    compose.setContent {
      CompositionLocalProvider(LocalPaletteChoice provides palette) {
        SadadTheme(dark = dark) { surface = MaterialTheme.colorScheme.surface }
      }
    }
    assertEquals(Color(byDefault), surface)
    palette = PaletteChoice.CLASSIC
    compose.waitForIdle()
    assertEquals(Color(classic), surface)
  }

  @Test
  fun textThatSetsOnlyASizeInheritsNoLineHeight() {
    var inherited: TextStyle? = null
    compose.setContent { SadadTheme { inherited = LocalTextStyle.current } }
    assertEquals(16.sp, inherited?.fontSize)
    assertEquals(TextUnit.Unspecified, inherited?.lineHeight)
  }
}
