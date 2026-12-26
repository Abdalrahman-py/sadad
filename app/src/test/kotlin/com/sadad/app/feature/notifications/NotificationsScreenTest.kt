package com.sadad.app.feature.notifications

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import com.sadad.app.ui.UiTestApplication
import com.sadad.app.ui.WithAppSnackbar
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.ledger.Cents
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class NotificationsScreenTest {
  private val compose = createComposeRule()
  private val temporary = TemporaryFolder()

  // JUnit does not order two @Rule fields; the folder must outlive the composition that writes it.
  @get:Rule val rules: RuleChain = RuleChain.outerRule(temporary).around(compose)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  // Waits out a write still in flight, which would otherwise rename into a deleted folder and fail
  // the test with "Unable to rename … .tmp".
  @After fun close() = runBlocking { scope.coroutineContext.job.cancelAndJoin() }

  @Test
  fun emptyInboxExplainsThatThereAreNoDueReminders() {
    val reminders = DueReminders(File(temporary.root, "reminders.preferences_pb"), scope)
    compose.setContent {
      SadadTheme { WithAppSnackbar { NotificationsScreen(reminders, "store") } }
    }
    compose.onNodeWithText("لا توجد إشعارات استحقاق حالياً").assertIsDisplayed()
  }

  /** Not isolated, the Arabic line draws the number before ₪. */
  @Test
  fun aReminderKeepsItsAmountLeftToRight() {
    val reminders = DueReminders(File(temporary.root, "reminders.preferences_pb"), scope)
    runBlocking {
      reminders.record(
          Reminder(
              "store",
              "debt",
              "contact",
              "سامي",
              "المتجر",
              Cents(123_450),
              "2026-10-17",
              "today",
              1,
          )
      )
    }
    compose.setContent {
      SadadTheme { WithAppSnackbar { NotificationsScreen(reminders, "store") } }
    }
    compose.waitUntil(10_000) {
      compose.onAllNodesWithText("سامي").fetchSemanticsNodes().isNotEmpty()
    }
    compose.onNodeWithText("\u2066₪\u00A01,234.5\u2069", substring = true).assertIsDisplayed()
  }

  @Test
  fun markDoneOffersUndoBeforeMovingTheReminderToTrash() {
    val reminders = DueReminders(File(temporary.root, "reminders.preferences_pb"), scope)
    val reminder =
        Reminder(
            "store",
            "debt",
            "contact",
            "سامي",
            "المتجر",
            Cents(12000),
            "2026-10-17",
            "today",
            1,
        )
    runBlocking { reminders.record(reminder) }
    compose.setContent {
      SadadTheme { WithAppSnackbar { NotificationsScreen(reminders, "store") } }
    }
    // The inbox arrives from DataStore on a coroutine; a 1 s default is enough on a fast machine
    // and not on a loaded CI runner, so wait as long as the undo timer below does.
    try {
      compose.waitUntil(10_000) {
        compose.onAllNodesWithText("سامي").fetchSemanticsNodes().isNotEmpty()
      }
    } catch (timeout: ComposeTimeoutException) {
      // This wait timed out once on CI and never again in 2,300 repeats, so the failure has to say
      // whether the row was stored, what the screen held, and which thread was stuck.
      val stored = runBlocking { withTimeoutOrNull(2_000) { reminders.inbox("store").first() } }
      val threads =
          Thread.getAllStackTraces().entries.joinToString("\n") { (thread, stack) ->
            "${thread.name} ${thread.state} ${stack.take(12).joinToString(" < ")}"
          }
      val tree = compose.onRoot().printToString()
      throw AssertionError("stored=$stored\n$tree\n$threads", timeout)
    }
    // The whole row does its one thing, not only the word.
    compose.onNodeWithText("سامي").assertHasClickAction().performClick()
    compose.onNodeWithText("تم حذف الإشعار ونقله إلى المحذوفات.").assertIsDisplayed()
    compose.onNodeWithText("تراجع").performClick()
    compose.onNodeWithText("سامي").assertIsDisplayed()
    compose.onNodeWithText("تحديد الإشعار كمكتمل").performClick()
    compose.mainClock.advanceTimeBy(6000)
    compose.waitUntil(10000) { runBlocking { reminders.inbox("store").first().isEmpty() } }
  }
}
