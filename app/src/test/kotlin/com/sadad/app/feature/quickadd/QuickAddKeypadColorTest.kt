package com.sadad.app.feature.quickadd

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadDarkColors
import com.sadad.app.ui.theme.SadadLightColors
import com.sadad.app.ui.theme.SadadTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The keypad's drawn colours: «+» and «⌫» in the accent, neutral digits, one filled accent. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = UiTestApplication::class, qualifiers = "w411dp-h891dp-xhdpi")
class QuickAddKeypadColorTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()

  @Test fun inLight() = keypadColours(dark = false, SadadLightColors)

  @Test fun inDark() = keypadColours(dark = true, SadadDarkColors)

  private fun keypadColours(dark: Boolean, scheme: ColorScheme) {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val contact = runBlocking {
        checkNotNull(fixture.graph.current.value)
            .repository
            .addContact("خالد", null, null, null, null)
            .getOrThrow()
            .also { fixture.settleAll() }
      }
      val model =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  contact,
                  false,
                  SavedStateHandle(),
                  PendingEntries(100),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent {
        SadadTheme(dark = dark) {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            QuickAddScreen(
                contactId = contact,
                payment = false,
                onOpenContact = {},
                onOpenTrash = {},
                viewModel = model,
            )
          }
        }
      }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.KEYPAD).fetchSemanticsNodes().isNotEmpty()
      }

      for (key in listOf("+", "del", "1")) {
        val pixels = pixels(QuickAddTags.key(key))
        assertEquals("$key container", scheme.surfaceContainerHigh.toArgb(), fill(pixels))
        val ink = if (key == "1") scheme.onSurface else scheme.primary
        assertTrue("$key ink", ink.toArgb() in pixels)
      }
      assertFalse("digits stay neutral", has(pixels(QuickAddTags.key("1")), scheme.primary))
      assertEquals(
          "the checked toggle is not a second filled accent",
          scheme.secondaryContainer.toArgb(),
          fill(pixels(QuickAddTags.DEBT)),
      )
    }
  }

  private fun pixels(tag: String): List<Int> {
    val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return pixels.toList()
  }

  private fun fill(pixels: List<Int>) = pixels.groupingBy { it }.eachCount().maxBy { it.value }.key

  private fun has(pixels: List<Int>, colour: Color) = colour.toArgb() in pixels
}
