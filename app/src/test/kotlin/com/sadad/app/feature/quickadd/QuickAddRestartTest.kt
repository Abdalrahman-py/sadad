package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.Home
import com.sadad.app.ui.People
import com.sadad.app.ui.QuickAdd
import com.sadad.app.ui.SadadShell
import com.sadad.app.ui.ScreenTag
import com.sadad.app.ui.Store
import com.sadad.app.ui.SyncDot
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.CommandType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bottom bar's «+» on Quick Add starts a new entry, asking first when typing would be lost. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddRestartTest {
  @get:Rule val compose = createComposeRule()
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun aTypedAmountAsksFirstAndConfirmingStartsABlankEntry() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val saved = SavedStateHandle()
      val model = fixture.model(saved)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("1")
      model.press("+")
      model.press("2")
      model.onNoteChange("خبز")
      model.onDueDateChange("2026-12-01")

      model.requestRestart()
      assertTrue(model.state.value.restartAsk)
      assertEquals("nothing is dropped before the answer", "2", model.state.value.amount)

      model.confirmRestart()
      val state = model.state.value
      assertEquals(QuickAddStep.PICKER, state.step)
      assertFalse(state.restartAsk)
      assertEquals("", state.amount)
      assertTrue(state.terms.isEmpty())
      assertEquals("", state.note)
      assertNull(state.dueDate)
      assertNull(state.selected)
      // Recreated after process death, the entry stays blank.
      assertEquals("", saved.get<String>("quickadd:amount"))
      assertEquals("", saved.get<String>("quickadd:terms"))
      assertEquals("", saved.get<String>("quickadd:note"))
      assertNull(saved.get<String>("quickadd:due-date"))
    }
  }

  @Test
  fun keepingTheEntryLeavesItAsItWas() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("7")

      model.requestRestart()
      model.dismissRestart()

      val state = model.state.value
      assertFalse(state.restartAsk)
      assertEquals(QuickAddStep.AMOUNT, state.step)
      assertEquals("7", state.amount)
      assertEquals(contact, state.selected?.id)
    }
  }

  @Test
  fun withNothingTypedTheEntryResetsAtOnce() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val model = fixture.model()
      model.state.first { it.loaded }
      // A chosen person alone is not worth a dialog.
      model.pick(contact)

      model.requestRestart()

      val state = model.state.value
      assertFalse(state.restartAsk)
      assertEquals(QuickAddStep.PICKER, state.step)
      assertNull(state.selected)
    }
  }

  @Test
  fun aSaveStartsABlankEntryAndTheAppStoppingQueuesItOnceInTheOutbox() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      // Longer than the test waits, so only the stop can have queued the row.
      val pending = PendingEntries(60_000)
      val model = fixture.model(pending = pending)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("4")
      model.press("0")
      model.chooseNoNote()
      model.save(context)
      pending.current.first { it != null }
      assertEquals(QuickAddStep.PICKER, model.state.first { it.selected == null }.step)
      assertFalse("nothing typed on the blank entry, so no dialog", model.state.value.restartAsk)

      assertEquals(
          "held for the window, not queued",
          OutboxState.HELD,
          store.outbox.snapshot().single().state,
      )

      // ON_STOP, then a trim request: the second finds nothing left to queue.
      pending.commitAll()
      pending.commitAll()

      val deadline = System.currentTimeMillis() + 5_000
      while (
          store.outbox.snapshot().single().state != OutboxState.QUEUED &&
              System.currentTimeMillis() < deadline
      ) {
        Thread.sleep(10)
      }
      Thread.sleep(300)
      val row = store.outbox.snapshot().single()
      assertEquals(CommandType.DEBT_CREATE, row.type)
      assertEquals(OutboxState.QUEUED, row.state)
    }
  }

  @Test
  fun theRecordButtonOnTheAmountStepAsksAndConfirmingShowsThePicker() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val contact = runBlocking { fixture.settledContact("خالد") }
      val model =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  contact,
                  false,
                  SavedStateHandle(),
                  PendingEntries(100),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      lateinit var nav: NavHostController
      fun published() = nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(QUICK_ADD_TYPED)
      compose.setContent {
        SadadTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            nav = rememberNavController()
            SadadShell(
                navController = nav,
                startDestination = QuickAdd(contact),
                syncDot = SyncDot.NONE,
            ) {
              composable<QuickAdd> {
                QuickAddScreen(
                    contactId = contact,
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
        compose.onAllNodesWithTag(QuickAddTags.KEYPAD).fetchSemanticsNodes().isNotEmpty()
      }
      compose.runOnIdle { assertEquals(false, published()) }
      // The keypad scrolls on Robolectric's default 320x470 dp screen.
      compose.onNodeWithTag(QuickAddTags.key("1")).performScrollTo().performClick()
      compose.onNodeWithTag(QuickAddTags.key("2")).performScrollTo().performClick()
      compose.runOnIdle { assertEquals("12", model.state.value.amount) }
      compose.runOnIdle { assertEquals(true, published()) }

      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.onNodeWithTag(QuickAddTags.RESTART).assertExists()
      compose.onNodeWithText("تجاهل المدخل الحالي؟").assertExists()

      compose.onNodeWithText("تجاهل").performClick()
      compose.waitUntil(5_000) {
        compose.onAllNodesWithTag(QuickAddTags.SEARCH).fetchSemanticsNodes().isNotEmpty()
      }
      compose.onNodeWithTag(QuickAddTags.RESTART).assertDoesNotExist()
      compose.runOnIdle { assertEquals("", model.state.value.amount) }
    }
  }

  @Test
  fun aBlankNewPersonFormNeverReplacesAParkedEntry() {
    val fixture = runBlocking { TestGraph.signedIn() }
    fixture.use {
      val contact = runBlocking { fixture.settledContact("خالد") }
      lateinit var nav: NavHostController
      // The Quick Add on screen.
      var shown: QuickAddViewModel? = null
      fun model() = checkNotNull(shown)
      compose.setContent {
        SadadTheme {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            nav = rememberNavController()
            SadadShell(navController = nav, startDestination = Home, syncDot = SyncDot.NONE) {
              composable<Home> { Text("stub-home") }
              composable<People> { Text("stub-people") }
              composable<Store> { Text("stub-store") }
              composable<QuickAdd> {
                val current = viewModel {
                  QuickAddViewModel(
                          fixture.graph.quickAddSource(),
                          null,
                          false,
                          createSavedStateHandle(),
                          PendingEntries(100),
                      )
                      .also { fixture.closeWithStore(it.viewModelScope) }
                }
                shown = current
                QuickAddScreen(
                    contactId = null,
                    payment = false,
                    onOpenTrash = {},
                    viewModel = current,
                )
              }
            }
          }
        }
      }
      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.waitUntil(5_000) { shown?.state?.value?.loaded == true }
      compose.runOnIdle {
        model().pick(contact)
        model().press("5")
        model().press("0")
      }
      compose.waitForIdle()
      compose.onNodeWithTag(ScreenTag.NAV_PEOPLE).performClick()

      val parked = model()
      compose.runOnIdle { nav.navigate(QuickAdd()) }
      compose.waitUntil(5_000) { model() !== parked && model().state.value.loaded }
      compose.runOnIdle { model().addNewPerson() }
      compose.waitForIdle()
      compose.onNodeWithTag(ScreenTag.NAV_STORE).performClick()

      compose.onNodeWithTag(ScreenTag.NAV_RECORD).performClick()
      compose.runOnIdle { assertEquals("50", model().state.value.amount) }
    }
  }

  private suspend fun TestGraph.settledContact(name: String): String =
      checkNotNull(graph.current.value)
          .repository
          .addContact(name, null, null, null, null)
          .getOrThrow()
          .also { settleAll() }

  private fun TestGraph.model(
      saved: SavedStateHandle = SavedStateHandle(),
      pending: PendingEntries = PendingEntries(300),
  ): QuickAddViewModel =
      QuickAddViewModel(graph.quickAddSource(), null, false, saved, pending).also {
        closeWithStore(it.viewModelScope)
      }
}
