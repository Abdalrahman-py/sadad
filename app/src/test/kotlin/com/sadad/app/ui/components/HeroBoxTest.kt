package com.sadad.app.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class HeroBoxTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun theHeroShowsItsLabelFigureAndLine() {
    compose.setContent {
      SadadTheme { HeroBox(label = "على الزبائن", figure = "₪ 250", line = "المتجر عليه ₪ 40") }
    }
    compose.onNodeWithTag(HERO_LABEL_TAG).assertTextEquals("على الزبائن")
    compose.onNodeWithTag(HERO_FIGURE_TAG).assertTextEquals("₪ 250")
    compose.onNodeWithTag(HERO_LINE_TAG).assertIsDisplayed().assertTextEquals("المتجر عليه ₪ 40")
  }

  @Test
  fun withoutALineTheHeroShowsOnlyLabelAndFigure() {
    compose.setContent { SadadTheme { HeroBox(label = "على الزبائن", figure = "₪ 250") } }
    compose.onNodeWithTag(HERO_FIGURE_TAG).assertIsDisplayed()
    compose.onNodeWithTag(HERO_LINE_TAG).assertDoesNotExist()
  }
}
