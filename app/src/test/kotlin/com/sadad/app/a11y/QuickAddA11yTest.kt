package com.sadad.app.a11y

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sadad.app.LocalGraph
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.quickadd.PendingEntries
import com.sadad.app.feature.quickadd.PendingEntrySnackbar
import com.sadad.app.feature.quickadd.QuickAddNewPersonTags
import com.sadad.app.feature.quickadd.QuickAddScreen
import com.sadad.app.feature.quickadd.QuickAddTags
import com.sadad.app.feature.quickadd.QuickAddViewModel
import com.sadad.app.feature.quickadd.quickAddSource
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.components.AppSnackbarHost
import com.sadad.app.ui.components.UNDO_RING_TAG
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The recording flow at both font sizes: the picker, and the keypad whose twelve keys are the only
 * way to type an amount. Every target has to be reachable and spoken, at 360 dp and at the largest
 * font, because this is the screen a shop uses with one hand.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class QuickAddA11yTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val closeables = mutableListOf<AutoCloseable>()

  @After fun close() = closeables.forEach(AutoCloseable::close)

  @Test fun picker() = picker(NORMAL_FONT)

  @Test fun pickerAtLargestFont() = picker(LARGEST_FONT)

  @Test
  fun theKeysOfTheAmountStepAreSpokenAndBigEnough() = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(NORMAL_FONT) { screen(model) }
    val person = model.state.value.people.first()
    compose.onNodeWithTag(QuickAddTags.person(person.id)).performClick()
    compose.waitForIdle()

    compose.assertAccessible(hasTestTag(QuickAddTags.SAVE))
    for (key in listOf("1", "5", "+", "del")) {
      compose.onNodeWithTag(QuickAddTags.key(key)).assertIsDisplayed()
    }
    // The two keys whose face is not a digit are spoken, not just drawn.
    compose.onNodeWithContentDescription("حذف").assertIsDisplayed()
    compose
        .onNodeWithContentDescription("جمع المبلغ؛ اضغط مطولًا للفاصلة العشرية")
        .assertIsDisplayed()
  }

  @Test
  fun theModeTogglesSayWhichOneIsOn() = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(NORMAL_FONT) { screen(model) }
    compose.onNodeWithTag(QuickAddTags.person(model.state.value.people.first().id)).performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(QuickAddTags.DEBT).assertIsOn()
    compose.onNodeWithTag(QuickAddTags.PAY).assertIsOff()
    compose.onNodeWithTag(QuickAddTags.PAY).performClick()
    compose.onNodeWithTag(QuickAddTags.PAY).assertIsOn()
    compose.onNodeWithTag(QuickAddTags.DEBT).assertIsOff()
    // Tapping the mode that is already on keeps it on.
    compose.onNodeWithTag(QuickAddTags.PAY).performClick()
    compose.onNodeWithTag(QuickAddTags.PAY).assertIsOn()
  }

  @Test
  fun aLongPressOnPlusTypesTheDecimalMarkOnly() = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(NORMAL_FONT) { screen(model) }
    compose.onNodeWithTag(QuickAddTags.person(model.state.value.people.first().id)).performClick()
    compose.waitForIdle()

    val plus = compose.onNodeWithTag(QuickAddTags.key("+"))
    plus.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
    compose.onNodeWithTag(QuickAddTags.key("5")).performClick()
    plus.performTouchInput { longClick() }
    compose.waitForIdle()

    assertEquals("5.", model.state.value.amount)
    assertEquals(emptyList<String>(), model.state.value.terms)
  }

  @Test
  fun aSaveOpensABlankEntryAndAnUndoSnackbarWithItsRing() = compose.withStore { fixture ->
    val pending = fixture.graph.pendingEntries
    val model = modelFor(fixture, seedPerson = true, pending = pending)
    val host = SnackbarHostState()
    compose.showAt(NORMAL_FONT) {
      CompositionLocalProvider(LocalGraph provides fixture.graph) {
        Box(Modifier.fillMaxSize()) {
          screen(model)
          PendingEntrySnackbar(host)
          Box(Modifier.align(Alignment.BottomCenter)) { AppSnackbarHost(host) }
        }
      }
    }
    compose.onNodeWithTag(QuickAddTags.person(model.state.value.people.first().id)).performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(QuickAddTags.key("2")).performClick()
    compose.onNodeWithTag(QuickAddTags.key("5")).performClick()
    compose.onNodeWithTag(QuickAddTags.NOTE_NONE).performClick()
    compose.onNodeWithTag(QuickAddTags.SAVE).performClick()
    // The snackbar shows once the outbox holds the entry (ticket 181), off the main thread.
    compose.waitUntil(5_000) {
      compose.onAllNodesWithText("سجّل ₪25 على خالد يوسف").fetchSemanticsNodes().isNotEmpty()
    }

    // The next customer: a blank entry, its search ready to type in.
    compose.waitUntil(5_000) {
      compose.onAllNodesWithTag(QuickAddTags.SEARCH).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNodeWithTag(QuickAddTags.SEARCH).assertIsFocused()
    compose.onNodeWithTag(UNDO_RING_TAG).assertExists()
    compose.assertAccessible(hasText("تراجع"))

    compose.onNodeWithText("تراجع").performClick()
    compose.waitUntil(5_000) { pending.current.value == null }
    compose.waitForIdle()
    compose.onNodeWithText("سجّل ₪25 على خالد يوسف").assertDoesNotExist()
  }

  @Test fun newPersonStep() = newPersonStep(NORMAL_FONT)

  @Test fun newPersonStepAtLargestFont() = newPersonStep(LARGEST_FONT)

  @Test
  fun theFromContactsRowIsReachable() = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(NORMAL_FONT) { screen(model) }
    compose.runOnIdle { model.onQueryChange("منى") }
    compose.waitForIdle()

    compose.assertAccessible(
        hasTestTag(QuickAddTags.ADD_NEW),
        hasTestTag(QuickAddNewPersonTags.FROM_CONTACTS),
    )
  }

  private fun newPersonStep(fontScale: Float) = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(fontScale) { screen(model) }
    compose.runOnIdle {
      model.onQueryChange("منى")
      model.addNewPerson()
    }
    compose.waitForIdle()

    compose.assertAccessible(hasTestTag(QuickAddNewPersonTags.CONTINUE))
  }

  private fun picker(fontScale: Float) = compose.withStore { fixture ->
    val model = modelFor(fixture, seedPerson = true)
    compose.showAt(fontScale) { screen(model) }
    // The last row a finger has to reach at this font size.
    compose.assertAccessible(hasTestTag(QuickAddTags.person(model.state.value.people.first().id)))
  }

  private fun modelFor(
      fixture: com.sadad.app.testing.TestGraph,
      seedPerson: Boolean,
      pending: PendingEntries = PendingEntries(),
  ): QuickAddViewModel {
    if (seedPerson) {
      awaiting {
        checkNotNull(fixture.graph.current.value)
            .repository
            .addContact("خالد يوسف", "0599123482", null, null, null)
            .getOrThrow()
        fixture.settleAll()
      }
    }
    // The fixture cancels the model's scope before it closes the store, so nothing runs past
    // resetMain.
    val model =
        QuickAddViewModel(fixture.graph.quickAddSource(), null, false, SavedStateHandle(), pending)
            .also { fixture.closeWithStore(it.viewModelScope) }
    awaiting { model.state.first { it.loaded && it.people.isNotEmpty() } }
    return model
  }

  @androidx.compose.runtime.Composable
  private fun screen(model: QuickAddViewModel) {
    QuickAddScreen(
        contactId = null,
        payment = false,
        onOpenContact = {},
        onOpenTrash = {},
        viewModel = model,
    )
  }
}
