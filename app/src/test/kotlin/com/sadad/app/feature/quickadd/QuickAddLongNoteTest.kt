package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.a11y.LARGEST_FONT
import com.sadad.app.a11y.NORMAL_FONT
import com.sadad.app.a11y.PHONE_QUALIFIERS
import com.sadad.app.a11y.awaiting
import com.sadad.app.a11y.showAt
import com.sadad.app.a11y.withStore
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.ui.QuickAdd
import com.sadad.app.ui.SadadShell
import com.sadad.app.ui.SyncDot
import com.sadad.app.ui.UiTestApplication
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The longest note on a 360x800 dp phone, inside the real bars: nothing is squeezed away. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class QuickAddLongNoteTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test fun theAmountAndTheSentenceStayReadable() = longNote(NORMAL_FONT)

  @Test fun theAmountAndTheSentenceStayReadableAtTheLargestFont() = longNote(LARGEST_FONT)

  private fun longNote(fontScale: Float) = compose.withStore { fixture ->
    val person = awaiting {
      checkNotNull(fixture.graph.current.value)
          .repository
          .addContact("خالد يوسف", "0599123482", null, null, null)
          .getOrThrow()
          .also { fixture.settleAll() }
    }
    val model =
        QuickAddViewModel(
                fixture.graph.quickAddSource(),
                null,
                false,
                SavedStateHandle(),
                PendingEntries(),
            )
            .also { fixture.closeWithStore(it.viewModelScope) }
    awaiting { model.state.first { it.loaded && it.people.isNotEmpty() } }
    compose.showAt(fontScale) {
      SadadShell(rememberNavController(), startDestination = QuickAdd(), SyncDot.NONE) {
        composable<QuickAdd> {
          QuickAddScreen(contactId = null, payment = false, onOpenTrash = {}, viewModel = model)
        }
      }
    }
    compose.runOnIdle {
      model.pick(person)
      for (key in "9999999.99") model.press(key.toString())
      model.onNoteChange("خبز وحليب وسكر، ".repeat(20).take(NOTE_MAX_CHARS))
    }

    val amount = compose.onNodeWithTag(QuickAddTags.AMOUNT).assertIsDisplayed()
    assertWhole("the amount", amount.fetchSemanticsNode())
    assertEquals("the amount is one line", 1, amount.fetchSemanticsNode().textLayout().lineCount)

    val save = compose.onNodeWithTag(QuickAddTags.SAVE).assertIsDisplayed()
    val sentence =
        compose
            .onNode(hasText(model.sentence(context)), useUnmergedTree = true)
            .fetchSemanticsNode()
    // Height only: Robolectric's font metrics fire the width flag on text that fits.
    assertFalse("the sentence is cut", sentence.textLayout().didOverflowHeight)
    if (fontScale == NORMAL_FONT) {
      assertWhole("the save button", save.fetchSemanticsNode())
    } else {
      // Too long for the screen: the button scrolls in its own area, down to its last line.
      compose
          .onNode(hasScrollAction() and hasAnyDescendant(hasTestTag(QuickAddTags.SAVE)))
          .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
      compose.waitForIdle()
      val node = save.fetchSemanticsNode()
      assertEquals(
          "the last line is reached",
          node.positionInRoot.y + node.size.height,
          node.boundsInRoot.bottom,
          1f,
      )
    }
  }

  /** What is visible of [node] is all of it, and its text fits it. */
  private fun assertWhole(what: String, node: SemanticsNode) {
    assertEquals("$what is clipped", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
    assertEquals("$what is clipped", node.size.width.toFloat(), node.boundsInRoot.width, 1f)
    if (SemanticsActions.GetTextLayoutResult in node.config)
        assertFalse("$what is cut", node.textLayout().hasVisualOverflow)
  }

  private fun SemanticsNode.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    return results.single()
  }
}
