package com.sadad.app.feature.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.ledger.receiptOf
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedDebt
import com.sadad.app.testing.seedPayment
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.bellCount
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.Direction
import com.sadad.ledger.ReceiptStatus
import java.io.File
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Answers every queued row of the open store with [code]: refused, and in no balance. */
internal suspend fun TestGraph.refuseQueued(code: String) {
  val outbox = checkNotNull(graph.current.value).outbox
  outbox.settle(
      outbox
          .snapshot()
          .filter { it.state == OutboxState.QUEUED }
          .map { receiptOf(it.command, ReceiptStatus.REJECTED, code) }
  )
}

/** سامي owes 100 and a Payment of 60 on it was refused; returns their id. */
internal suspend fun TestGraph.seedRefusedPayment(): String {
  val scope = checkNotNull(graph.current.value)
  val person = scope.repository.addContact("سامي", null, null, null, null).getOrThrow()
  settleAll()
  val debt = scope.seedDebt(person, amount = Cents(10_000))
  settleAll()
  scope.seedPayment(debt, Cents(6_000))
  refuseQueued("overpayment")
  return person
}

/** The refused entries on «الإشعارات», from the outbox to the screen and back (#461). */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class RefusedEntriesTest {
  private val compose = createComposeRule()
  private val temporary = TemporaryFolder()
  @get:Rule val rules: RuleChain = RuleChain.outerRule(temporary).around(compose)

  private val files = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val reminders by lazy {
    DueReminders(File(temporary.root, "reminders.preferences_pb"), files)
  }
  private lateinit var fixture: TestGraph
  private var shown by mutableStateOf(true)
  private val opened = mutableListOf<String>()

  @Before
  fun open() {
    fixture = awaiting { TestGraph.signedIn() }
  }

  @After
  fun close() {
    // Off the screen first, so no query runs against the closing database.
    shown = false
    compose.waitForIdle()
    fixture.close()
    runBlocking { files.coroutineContext[Job]?.cancelAndJoin() }
  }

  @Test
  fun aRefusedPaymentArrivesOnTheOpenPageAboveTheReminders() {
    awaiting { (1..12).forEach { reminders.record(reminder(it)) } }
    showPage()
    waitFor("ليلى 12")

    awaiting { fixture.seedRefusedPayment() }
    waitFor("سامي")

    compose.onNodeWithText("لم تُقبل على هذا الجهاز").assertIsDisplayed()
    compose.onNodeWithText("سامي").assertIsDisplayed()
    compose.onNodeWithText("₪\u00A060", substring = true).assertIsDisplayed()
    compose.onNodeWithText("مرفوضة: الدفعة تتجاوز المتبقي على الدين.").assertIsDisplayed()
    val refused = compose.onNodeWithText("سامي").getBoundsInRoot()
    val reminder = compose.onNodeWithText("ليلى 12").getBoundsInRoot()
    assertTrue(refused.bottom <= reminder.top)
  }

  @Test
  fun tappingARefusedEntryOpensItsPerson() {
    val person = awaiting { fixture.seedRefusedPayment() }
    showPage()
    waitFor("سامي")

    compose.onNodeWithText("سامي").performClick()

    assertEquals(listOf(person), opened)
  }

  @Test
  fun dismissingKeepsTheEntryOnUndoAndDeletesItWhenTheSnackbarPasses() {
    awaiting { fixture.seedRefusedPayment() }
    showPage()
    waitFor("سامي")

    compose.onNodeWithText("تجاهل").performClick()
    compose.onNodeWithText("سيُحذف الإدخال المرفوض وما يعتمد عليه.").assertIsDisplayed()
    // A second tap would queue a second window that «تراجع» on this one does not stop.
    compose.onNodeWithText("تجاهل").assertIsNotEnabled()
    compose.onNodeWithText("تراجع").performClick()
    compose.waitForIdle()
    assertEquals(1, rows())
    compose.onNodeWithText("سامي").assertIsDisplayed()

    compose.onNodeWithText("تجاهل").performClick()
    assertEquals(1, rows())
    compose.mainClock.advanceTimeBy(6_000)
    compose.waitUntil(10_000) { rows() == 0 }
    compose.waitUntil(10_000) {
      compose.onAllNodesWithText("سامي").fetchSemanticsNodes().isEmpty()
    }
  }

  @Test
  fun dismissingARefusedDebtTakesTheRefusedPaymentOnIt() {
    awaiting {
      val scope = checkNotNull(fixture.graph.current.value)
      val person = scope.repository.addContact("سامي", null, null, null, null).getOrThrow()
      fixture.settleAll()
      val debt = scope.seedDebt(person, amount = Cents(10_000))
      scope.seedPayment(debt, Cents(6_000))
      fixture.refuseQueued("store_permission_denied")
    }
    showPage()
    waitFor("سامي")
    compose.onAllNodesWithText("سامي").assertCountEquals(2)

    // Newest first: the Debt is the lower row. Semantics order is not screen order in a lazy list.
    val buttons = compose.onAllNodesWithText("تجاهل")
    val tops = buttons.fetchSemanticsNodes().map { it.boundsInRoot.top }
    buttons[tops.indexOf(tops.max())].performClick()
    buttons.assertAll(isNotEnabled())
    compose.mainClock.advanceTimeBy(6_000)

    compose.waitUntil(10_000) { fixture.graph.refusedEntries.dismissing.value.isEmpty() }
    val left = awaiting { checkNotNull(fixture.graph.current.value).outbox.snapshot() }
    assertEquals(emptyList<String>(), left.map { "${it.type} ${it.state}" })
  }

  @Test
  fun theBellCountsRefusedEntriesAndReadingThePageDoesNotClearThem() {
    awaiting {
      fixture.seedRefusedPayment()
      reminders.record(reminder(1))
    }
    val bell = bellCount(fixture.graph, reminders)
    assertEquals(2, awaiting { bell.first() })

    showPage()
    waitFor("سامي")

    awaiting { bell.first { it == 1 } }
    compose.waitForIdle()
    assertEquals(1, awaiting { bell.first() })
  }

  @Test
  fun aRefusedEntryFromAnEarlierYearShowsItsYear() {
    val now = ZonedDateTime.now()
    val lastYear = now.minusYears(1)
    awaiting {
      val scope = checkNotNull(fixture.graph.current.value)
      val person = scope.repository.addContact("سامي", null, null, null, null).getOrThrow()
      fixture.settleAll()
      scope.outbox.append(
          listOf(lastYear, now).map { at ->
            Commands.debtCreate(
                checkNotNull(scope.origin()),
                at.toInstant(),
                person,
                Direction.RECEIVABLE,
                Cents(1_000),
            )
          }
      )
      fixture.refuseQueued("overpayment")
    }
    showPage()
    waitFor("سامي")

    compose.onNodeWithText(lastYear.year.toString(), substring = true).assertExists()
    compose.onAllNodesWithText(now.year.toString(), substring = true).assertCountEquals(0)
  }

  private fun rows(): Int = awaiting {
    checkNotNull(fixture.graph.current.value).outbox.snapshot().size
  }

  private fun showPage() = compose.setContent {
    SadadTheme {
      WithAppSnackbar {
        if (shown) {
          NotificationsScreen(
              reminders,
              STORE_A,
              refused = fixture.graph.refusedEntries,
              onOpenContact = { opened += it },
          )
        }
      }
    }
  }

  private fun waitFor(text: String) =
      compose.waitUntil(10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
      }

  private fun reminder(number: Int) =
      Reminder(
          STORE_A,
          "debt$number",
          "contact$number",
          "ليلى $number",
          "المتجر",
          Cents(12_000),
          "2026-10-17",
          "today",
          number.toLong(),
      )

  private fun <T> awaiting(block: suspend () -> T): T = runBlocking {
    withTimeout(10_000) { block() }
  }
}
