package com.sadad.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import com.sadad.app.ui.UiTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The theme supplies Expressive motion, the stock shapes and the stock type scale in tnum. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class SadadThemeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun theThemeSuppliesTheExpressiveMotionAndTheStockShapes() {
    var motion: MotionScheme? = null
    var shapes: Shapes? = null
    compose.setContent {
      SadadTheme {
        motion = MaterialTheme.motionScheme
        shapes = MaterialTheme.shapes
      }
    }
    assertSame(MotionScheme.expressive(), motion)
    assertEquals(Shapes(), shapes)
  }

  @Test
  fun everyTypeStyleIsTheStockOneInTabularDigits() {
    var typography: Typography? = null
    compose.setContent { SadadTheme { typography = MaterialTheme.typography } }
    val stock = Typography()
    val getters = Typography::class.java.methods.filter { it.returnType == TextStyle::class.java }
    assertEquals(30, getters.size)
    getters.forEach { getter ->
      val style = getter.invoke(typography) as TextStyle
      assertEquals(getter.name, "tnum", style.fontFeatureSettings)
      assertEquals(getter.name, getter.invoke(stock), style.copy(fontFeatureSettings = null))
    }
  }
}
