package com.sadad.app.feature.settings

import com.sadad.app.data.db.Events
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.ledger.Refusal
import com.sadad.app.data.ledger.receiptOf
import com.sadad.app.data.session.MoveState
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contacts.contactDetailSource
import com.sadad.app.feature.contacts.contactId
import com.sadad.app.feature.quickadd.quickAddSource
import com.sadad.app.testing.STORE_A
import com.sadad.app.testing.STORE_B
import com.sadad.app.testing.TestGraph
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.Direction
import com.sadad.ledger.ReceiptStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The move to the Play app (#486): the Store screen's states through the real graph. */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class MoveTest {
  @get:Rule val main = MainDispatcherRule()

  private fun command() = Commands.contactCreate(Events.origin, Events.at(0), "سامي")

  @Test
  fun nothingIsShownWhenTheBuildIsNotTheOldApp() = runTest {
    TestGraph.signedIn().use { fixture ->
      SettingsKit(fixture).use { kit ->
        assertNull(kit.viewModel().state.first { it.loaded }.move)
      }
    }
  }

  @Test
  fun aMoveStartsFinishesAndCancelsAndSurvivesANewViewModel() = runTest {
    TestGraph.signedIn(oldApp = true).use { fixture ->
      SettingsKit(fixture).use { kit ->
        val model = kit.viewModel()
        assertEquals(MoveState.NOT_STARTED, model.state.first { it.move != null }.move?.state)

        model.move.start()
        model.state.first { it.move?.state == MoveState.STARTED }
        val recreated = kit.viewModel()
        recreated.state.first { it.move?.state == MoveState.STARTED }

        recreated.move.requestFinish()
        recreated.state.first { it.pending is Pending.FinishMove }
        recreated.move.confirmFinish()
        recreated.state.first { it.move?.state == MoveState.FINISHED }
        kit.viewModel().state.first { it.move?.state == MoveState.FINISHED }

        recreated.move.cancel()
        recreated.state.first { it.move?.state == MoveState.NOT_STARTED }
      }
    }
  }

  @Test
  fun aRefusedEntryIsCountedAndDoesNotBlockOnceConfirmed() = runTest {
    TestGraph.signedIn(oldApp = true).use { fixture ->
      SettingsKit(fixture).use { kit ->
        val debt =
            Commands.debtCreate(
                Events.origin,
                Events.at(1),
                contactId(1),
                Direction.RECEIVABLE,
                Cents(100),
            )
        val outbox = checkNotNull(fixture.graph.current.value).outbox
        outbox.append(listOf(debt))
        outbox.settle(listOf(receiptOf(debt, ReceiptStatus.REJECTED, "invalid_request")))
        val model = kit.viewModel()
        assertEquals(1, model.state.first { it.move?.refused == 1 }.move?.refused)

        model.move.requestFinish()
        val asked = model.state.first { it.pending is Pending.FinishMove }
        assertEquals(1, (asked.pending as Pending.FinishMove).refused)
        model.move.confirmFinish()

        model.state.first { it.move?.state == MoveState.FINISHED }
      }
    }
  }

  @Test
  fun finishingIsRefusedWhileAnEntryIsUnsent() = runTest {
    TestGraph.signedIn(oldApp = true).use { fixture ->
      SettingsKit(fixture).use { kit ->
        val model = kit.viewModel()
        model.state.first { it.move != null }
        model.move.start()
        model.state.first { it.move?.state == MoveState.STARTED }
        model.move.requestFinish()
        model.state.first { it.pending is Pending.FinishMove }
        // Saved after the dialog opened: the count is taken again at the confirmation.
        checkNotNull(fixture.graph.current.value).outbox.hold(listOf(command()))

        model.move.confirmFinish()

        val state = model.state.first { it.error == SettingsError.MOVE_UNSENT }
        assertEquals(MoveState.STARTED, state.move?.state)
        assertEquals(1, model.state.first { it.move?.unsent == 1 }.move?.unsent)
      }
    }
  }

  @Test
  fun aFinishedStoreRefusesQuickAddAndEntryDeletionWhileAnotherStoreRecords() = runTest {
    TestGraph.signedIn(oldApp = true).use { fixture ->
      fixture.graph.accounts.update(STORE_A) { it.copy(move = MoveState.FINISHED) }
      val quickAdd = checkNotNull(fixture.graph.quickAddSource().open())
      val contact = checkNotNull(fixture.graph.contactDetailSource().open())

      val held = runCatching { quickAdd.hold(listOf(command()), "entry") }
      val appended = runCatching { contact.append(listOf(command())) }

      assertTrue(held.exceptionOrNull() is Refusal.Invalid)
      assertTrue(appended.exceptionOrNull() is Refusal.Invalid)
      assertTrue(checkNotNull(fixture.graph.current.value).outbox.snapshot().isEmpty())

      fixture.signIn(STORE_B)
      val other = fixture.activate(STORE_B)
      checkNotNull(fixture.graph.quickAddSource().open()).hold(listOf(command()), "entry-b")
      assertEquals(listOf(OutboxState.HELD), other.outbox.snapshot().map { it.state })
    }
  }
}
