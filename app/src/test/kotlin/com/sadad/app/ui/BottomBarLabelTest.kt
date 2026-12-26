package com.sadad.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.rememberNavController
import com.sadad.app.ui.theme.SadadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every tab's word stays whole on one line, under an icon that stays inside the bar. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
// Real font metrics: the legacy shadow does not measure glyph widths.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BottomBarLabelTest {
  @get:Rule val compose = createComposeRule()

  private val tabs =
      mapOf(
          ScreenTag.NAV_HOME to "الرئيسية",
          ScreenTag.NAV_PEOPLE to "الأشخاص",
          ScreenTag.NAV_ACTIVITY to "الحركات",
          ScreenTag.NAV_STORE to "المتجر",
      )

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi")
  fun wholeAt320dpAndTheLargestFont() = check(fontScale = 2f)

  @Test
  @Config(qualifiers = "w360dp-h800dp-xxhdpi")
  fun wholeAt360dpAndTheLargestFont() = check(fontScale = 2f)

  @Test
  @Config(qualifiers = "w320dp-h640dp-xhdpi")
  fun fullSizeAt320dpAndTheNormalFont() = check(fontScale = 1f)

  private fun check(fontScale: Float) {
    compose.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density.density, fontScale),
          LocalLayoutDirection provides LayoutDirection.Rtl,
      ) {
        SadadTheme { SadadBottomBar(rememberNavController(), SyncDot.NONE) }
      }
    }
    val dp = compose.density.density
    val bar = compose.onNodeWithTag(ScreenTag.NAV_BAR).fetchSemanticsNode()

    for ((tag, word) in tabs) {
      val label = compose.onNode(hasText(word) and hasAnyAncestor(hasTestTag(tag)), true)
      val layouts = mutableListOf<TextLayoutResult>()
      label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
      val layout = layouts.single()
      assertEquals("$word: one line", 1, layout.lineCount)
      val drawn = layout.getLineRight(0) - layout.getLineLeft(0)
      assertTrue(
          "$word: nothing cut off, glyphs $drawn px in ${layout.size.width} px",
          drawn <= layout.size.width + 0.5f,
      )
      // The item places its label 32dp under the icon's top; the bar's surface starts 16dp down.
      val node = label.fetchSemanticsNode()
      val iconTop = node.positionInRoot.y - 32 * dp
      assertTrue("$word: icon above the bar", iconTop >= bar.positionInRoot.y + 16 * dp - 0.5f)
      assertTrue(
          "$word: label below the bar",
          node.positionInRoot.y + node.size.height <= bar.positionInRoot.y + bar.size.height + 0.5f,
      )
      if (fontScale == 1f) assertEquals(word, 12.sp, layout.layoutInput.style.fontSize)
    }
  }
}
