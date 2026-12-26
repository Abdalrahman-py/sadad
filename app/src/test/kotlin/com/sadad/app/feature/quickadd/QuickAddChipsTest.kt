package com.sadad.app.feature.quickadd

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sadad.app.a11y.PHONE_QUALIFIERS
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.PaymentMethod
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The two amount-step chips the board draws. They were inert (`Chip(…) {}`), so no quick-add debt
 * could carry a due date or a note. This drives the chip, not the constructor: the dialog is the
 * observable seam.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class, qualifiers = PHONE_QUALIFIERS)
class QuickAddChipsTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  @get:Rule val temporary = TemporaryFolder()

  @Test
  fun theAddNewRowOpensTheNewPersonStepNotTheContactForm() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val model =
          QuickAddViewModel(fixture.graph.quickAddSource(), null, false, SavedStateHandle()).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      compose.setContent {
        SadadTheme {
          QuickAddScreen(
              null,
              false,
              onOpenTrash = {},
              viewModel = model,
          )
        }
      }
      compose.runOnIdle { model.onQueryChange("إبراهيم") }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.ADD_NEW).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(QuickAddTags.ADD_NEW).performSemanticsAction(SemanticsActions.OnClick) {
        it()
      }
      org.junit.Assert.assertEquals(QuickAddStep.NEW_PERSON, model.state.value.step)
      org.junit.Assert.assertEquals("إبراهيم", model.state.value.newPerson?.name)
      compose.onNodeWithTag(QuickAddNewPersonTags.STEP).assertExists()
      runBlocking {
        assertTrue(checkNotNull(fixture.graph.current.value).outbox.snapshot().isEmpty())
      }
    }
  }

  @Test
  fun theDueChipOpensTheDatePicker() {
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
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      compose.setContent {
        SadadTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            QuickAddScreen(
                contactId = contact,
                payment = false,
                onOpenTrash = {},
                viewModel = model,
            )
          }
        }
      }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.DUE_CHIP).fetchSemanticsNodes().isNotEmpty()
      }

      compose.onNodeWithTag(QuickAddTags.DUE_CHIP).performSemanticsAction(
          SemanticsActions.OnClick
      ) {
        it()
      }

      assertTrue(
          "the due chip opens a date picker",
          compose.onAllNodesWithTag(QuickAddTags.DUE_DIALOG).fetchSemanticsNodes().isNotEmpty(),
      )
    }
  }

  @Test
  fun theChipsSayWhichOneIsOn() {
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
        SadadTheme {
          QuickAddScreen(
              contactId = contact,
              payment = false,
              onOpenTrash = {},
              viewModel = model,
          )
        }
      }
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.NOTE_CHIP).fetchSemanticsNodes().isNotEmpty()
      }

      compose.onNodeWithTag(QuickAddTags.NOTE_CHIP).assertIsNotSelected()
      compose.runOnIdle { model.onNoteChange("بضاعة") }
      compose.onNodeWithTag(QuickAddTags.NOTE_CHIP).assertIsSelected()
      compose.onNodeWithTag(QuickAddTags.NOTE_NONE).performSemanticsAction(
          SemanticsActions.OnClick
      ) {
        it()
      }
      compose.onNodeWithTag(QuickAddTags.NOTE_NONE).assertIsSelected()
      compose.onNodeWithTag(QuickAddTags.NOTE_CHIP).assertIsNotSelected()

      // «12 +»: the button names what a tap saves.
      compose.runOnIdle { for (key in listOf("1", "2", "+")) model.press(key) }
      compose.onNodeWithTag(QuickAddTags.SAVE).assertTextContains("سجّل ₪12 على خالد")

      compose.runOnIdle { model.toPayment() }
      // A Payment's note is optional: the chip is there, «بدون بيان» is not.
      compose.onNodeWithTag(QuickAddTags.NOTE_CHIP).assertExists()
      compose.onNodeWithTag(QuickAddTags.NOTE_NONE).assertDoesNotExist()
      compose.onNodeWithTag(QuickAddTags.method(PaymentMethod.BANK)).performClick()
      compose.onNodeWithTag(QuickAddTags.method(PaymentMethod.BANK)).assertIsSelected()
      compose.onNodeWithTag(QuickAddTags.method(PaymentMethod.CASH)).assertIsNotSelected()
    }
  }

  @Test
  fun theChipRowIsInOrderAndTheSaveSentenceIncludesTheNote() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val items =
        FrequentItems.create(scope, File(temporary.root, FrequentItems.FILE_NAME), listOf("كولا"))
    runBlocking { items.save(listOf("خبز", "حليب")).join() }
    val fixture = runBlocking { TestGraph.signedIn() }
    try {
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
          SadadTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
              QuickAddScreen(
                  contactId = contact,
                  payment = false,
                  onOpenTrash = {},
                  viewModel = model,
                  frequentItems = items,
              )
            }
          }
        }
        compose.waitUntil(5_000) {
          compose
              .onAllNodesWithTag(QuickAddTags.noteItem("حليب"))
              .fetchSemanticsNodes()
              .isNotEmpty()
        }

        // Right to left: «بدون بيان», «بيان آخر», the frequent items, then «الاستحقاق».
        val order =
            compose.onNodeWithTag(QuickAddTags.NOTE_ROW).fetchSemanticsNode().children.mapNotNull {
                child ->
              child.config.getOrNull(SemanticsProperties.TestTag)
            }
        assertEquals(
            "the chip row matches the spec's order",
            listOf(
                QuickAddTags.NOTE_NONE,
                QuickAddTags.NOTE_CHIP,
                QuickAddTags.noteItem("خبز"),
                QuickAddTags.noteItem("حليب"),
                QuickAddTags.DUE_CHIP,
            ),
            order,
        )

        compose.runOnIdle {
          model.press("2")
          model.press("5")
        }
        compose.onNodeWithTag(QuickAddTags.SAVE).assertIsNotEnabled()
        for (item in listOf("خبز", "حليب")) {
          compose.onNodeWithTag(QuickAddTags.noteItem(item)).performSemanticsAction(
              SemanticsActions.OnClick
          ) {
            it()
          }
        }
        compose.runOnIdle { assertEquals("خبز، حليب", model.state.value.note) }
        compose.onNodeWithTag(QuickAddTags.SAVE).assertIsEnabled()
        compose.onNodeWithTag(QuickAddTags.SAVE).assertTextContains("سجّل ₪25 على خالد: خبز، حليب")
      }
    } finally {
      runBlocking { scope.coroutineContext[Job]?.cancelAndJoin() }
    }
  }
}
