package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.LocalGraph
import com.sadad.app.R
import com.sadad.app.a11y.PHONE_QUALIFIERS
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.QuickAdd
import com.sadad.app.ui.SadadShell
import com.sadad.app.ui.SyncDot
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Saving lands on the picker: the last person first, tagged «الآن», with undo over the picker. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class QuickAddAfterSaveTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun savingReturnsToThePickerWithTheLastPersonFirstTaggedAndUndoOverIt() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val added = runBlocking {
        val scope = checkNotNull(fixture.graph.current.value)
        val first = scope.repository.addContact("خالد", "0599123456", null, null, null).getOrThrow()
        val second =
            scope.repository.addContact("سارة", "0598765432", null, null, null).getOrThrow()
        fixture.settleAll()
        listOf(first, second)
      }
      val pending = fixture.graph.pendingEntries
      val model =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  null,
                  false,
                  SavedStateHandle(),
                  pending,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      compose.setContent {
        SadadTheme {
          CompositionLocalProvider(
              LocalLayoutDirection provides LayoutDirection.Rtl,
              LocalGraph provides fixture.graph,
          ) {
            SadadShell(
                navController = rememberNavController(),
                startDestination = QuickAdd(),
                syncDot = SyncDot.NONE,
            ) {
              composable<QuickAdd> {
                QuickAddScreen(
                    contactId = null,
                    payment = false,
                    onOpenTrash = {},
                    viewModel = model,
                )
              }
            }
          }
        }
      }
      compose.waitUntil(5_000) {
        model.state.value.loaded && model.state.value.people.size == added.size
      }
      val chosen = model.state.value.people.last().id
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.person(chosen)).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(QuickAddTags.person(chosen)).performClick()
      compose.waitUntil(5_000) { model.state.value.step == QuickAddStep.AMOUNT }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.NOTE_NONE).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(QuickAddTags.key("7")).performClick()
      compose.onNodeWithTag(QuickAddTags.key("5")).performClick()
      compose.onNodeWithTag(QuickAddTags.NOTE_NONE).performClick()
      compose.onNodeWithTag(QuickAddTags.SAVE).performClick()

      compose.waitUntil(5_000) {
        model.state.value.step == QuickAddStep.PICKER && pending.current.value != null
      }
      compose.runOnIdle {
        assertEquals(chosen, model.state.value.recentId)
        assertEquals("the last person sorts first", chosen, model.state.value.people.first().id)
      }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithText("الآن").fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithText("الآن").assertIsDisplayed()
      // Part of the row's own node, so TalkBack reads it with the name.
      compose.onNodeWithTag(QuickAddTags.person(chosen)).assertTextContains("الآن")
      val undo = context.getString(R.string.quickadd_undo)
      compose.waitUntil(5_000) {
        compose.onAllNodesWithText(undo).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithText(undo).assertIsDisplayed().performClick()
      compose.waitUntil(5_000) { pending.current.value == null }
      val deadline = System.currentTimeMillis() + 5_000
      while (
          runBlocking {
            checkNotNull(fixture.graph.current.value).outbox.snapshot().isNotEmpty()
          } && System.currentTimeMillis() < deadline
      ) {
        Thread.sleep(10)
      }
      compose.runOnIdle { assertEquals(QuickAddStep.PICKER, model.state.value.step) }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithText("الآن").fetchSemanticsNodes().isEmpty()
      }
      runBlocking {
        assertTrue(
            "undo discards the held entry",
            checkNotNull(fixture.graph.current.value).outbox.snapshot().isEmpty(),
        )
      }
    }
  }
}
