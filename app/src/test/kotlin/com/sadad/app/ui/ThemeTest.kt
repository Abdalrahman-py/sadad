package com.sadad.app.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.app.ui.theme.sadadPalette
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
    assertEquals(Color(0xFFC6FED6), primary)
  }

  @Test
  @Config(qualifiers = "notnight")
  fun chosenDarkThemeOverridesALightDevice() {
    var dark: Boolean? = null
    compose.setContent { SadadTheme(dark = true) { dark = sadadPalette.isDark } }
    assertEquals(true, dark)
  }

  @Test
  @Config(qualifiers = "night")
  fun chosenLightThemeOverridesADarkDevice() {
    var dark: Boolean? = null
    compose.setContent { SadadTheme(dark = false) { dark = sadadPalette.isDark } }
    assertEquals(false, dark)
  }

  @Test
  fun textThatSetsOnlyASizeInheritsNoLineHeight() {
    var inherited: TextStyle? = null
    compose.setContent { SadadTheme { inherited = LocalTextStyle.current } }
    assertEquals(16.sp, inherited?.fontSize)
    assertEquals(TextUnit.Unspecified, inherited?.lineHeight)
  }
}
