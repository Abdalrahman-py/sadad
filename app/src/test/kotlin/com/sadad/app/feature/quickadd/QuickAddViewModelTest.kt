package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.db.Events
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.session.StoredInstallation
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.CommandType
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.DebtCreate
import com.sadad.ledger.DebtOffset
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.PaymentCreate
import com.sadad.ledger.PaymentMethod
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The one flow that records money. Everything here is about what reaches the outbox: which command,
 * with which direction and amount, and when — nothing may be queued before the undo window ends,
 * and nothing at all when the save is refused.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddViewModelTest {
  @Test
  fun aPersonSavedThroughTheFullFormCanReceiveADebtAndSurvivesSettlement() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val form =
          com.sadad.app.feature.contactform.ContactFormViewModel(
              store.repository,
              store.personLedger,
              store.account.storeUserId,
              context,
              SavedStateHandle(),
              initialName = "إبراهيم",
          )
      fixture.closeWithStore(form.viewModelScope)
      assertEquals("إبراهيم", form.state.value.name)
      form.onPhoneChange("0599123456")
      form.saveOnly()
      val id = checkNotNull(form.state.first { it.savedContactId != null }.savedContactId)
      val model =
          QuickAddViewModel(
              fixture.graph.quickAddSource(),
              id,
              false,
              SavedStateHandle(),
              PendingEntries(100),
          )
      fixture.closeWithStore(model.viewModelScope)
      model.state.first { it.selected?.id == id }
      model.press("2")
      model.press("5")
      model.press("8")
      model.chooseNoNote()
      model.save(context)
      store.awaitOutbox(2)
      val rows = store.outbox.snapshot()
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE),
          rows.map { it.type },
      )
      assertEquals(
          "0599123456",
          (rows.first().command.payload() as com.sadad.ledger.ContactCreate).phone,
      )
      assertEquals(listOf(rows.first().operationId), rows.last().command.dependsOn)
      fixture.settleAll()
      val records = store.personLedger.records(id)
      val view = checkNotNull(records).ledger
      val person = checkNotNull(view.contacts.firstOrNull { it.id == id })
      assertFalse(person.pending)
      assertEquals("إبراهيم", person.name)
      assertEquals(Cents(25_800), view.debts.first { it.contactId == id }.remaining)
    }
  }

  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun aCustomerDebtIsQueuedOnlyAfterTheUndoWindowAndSaysWhatItRecorded() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 1_000)

      model.state.first { it.loaded }
      model.onQueryChange("خالد")
      model.pick(contact)
      model.press("8")
      model.press("5")

      val amountStep = model.state.value
      assertEquals(QuickAddStep.AMOUNT, amountStep.step)
      assertEquals("سجّل ₪85 على خالد", model.sentence(context))
      assertTrue(
          "nothing is queued while the amount is on screen",
          store.outbox.snapshot().isEmpty(),
      )

      model.chooseNoNote()
      model.save(context)
      // The save waits off the main thread for the person's own view when it has not landed yet.
      assertEquals("سجّل ₪85 على خالد", pendingEntry().sentence)
      assertEquals(
          "the undo window holds the command, stored but not queued",
          listOf(OutboxState.HELD),
          store.outbox.snapshot().map { it.state },
      )

      store.awaitOutbox(1)

      val row = store.outbox.snapshot().single()
      assertEquals(CommandType.DEBT_CREATE, row.type)
      val payload = row.command.payload() as DebtCreate
      assertEquals(Direction.RECEIVABLE, payload.direction)
      assertEquals(Cents(8_500), payload.amountCents)
      assertEquals(contact, payload.contactId)
    }
  }

  @Test
  fun thePickerShowsOnlyTheMatches() = runTest {
    TestGraph.signedIn().use { fixture ->
      fixture.settledContact("خالد")
      fixture.settledContact("سارة")
      fixture.settledContact("سامي")
      val model = fixture.model()
      model.state.first { it.loaded && it.people.size == 3 }

      model.onQueryChange("سار")
      // The rows are found off the main thread; wait for the query's own result.
      model.state.first { it.people.size == 1 }

      assertEquals(listOf("سارة"), model.state.value.people.map { it.name })
      assertEquals(
          "the count is the rendered list, not a second number",
          1,
          model.state.value.people.size,
      )

      model.clearQuery()
      assertEquals(3, model.state.first { it.people.size == 3 }.people.size)
    }
  }

  @Test
  fun openingTheFlowForAContactSelectsThemAndStartsAtTheAmount() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val model =
          QuickAddViewModel(fixture.graph.quickAddSource(), contact, false, SavedStateHandle())
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded }

      assertEquals(contact, state.selected?.id)
      assertEquals(QuickAddStep.AMOUNT, state.step)
      assertEquals("خالد", state.personName)
    }
  }

  /** Ticket 181: the app dies inside the undo window; the next open records the entry. */
  @Test
  fun anEntryHeldWhenTheStoreClosesIsQueuedAndSyncedWhenItOpensAgain() = runTest {
    val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
    val recorder =
        object : com.sadad.app.data.sync.SyncScheduling {
          override fun syncNow(storeUserId: String) {
            asked += storeUserId
          }

          override fun schedulePeriodic(storeUserId: String) {}

          override fun cancel(storeUserId: String) {}
        }
    TestGraph.signedIn(sync = com.sadad.app.testing.SyncSettings(scheduler = recorder)).use {
        fixture ->
      val store = checkNotNull(fixture.graph.quickAddSource().open())
      val entry = Commands.contactCreate(Events.origin, Events.at(0), name = "خالد")
      store.hold(listOf(entry), entry.entityId)
      asked.clear()

      // The crash: the store closes with the row still held and nothing released it.
      fixture.graph.closeStore()
      fixture.graph.startRoute()

      val deadline = System.currentTimeMillis() + 5_000
      suspend fun reopened() = fixture.graph.current.value?.outbox?.snapshot().orEmpty()
      while (
          (reopened().none { it.state == OutboxState.QUEUED } || asked.isEmpty()) &&
              System.currentTimeMillis() < deadline
      ) {
        Thread.sleep(10)
      }
      assertEquals(
          listOf(entry.operationId to OutboxState.QUEUED),
          reopened().map { it.operationId to it.state },
      )
      assertTrue("the reopen asks for a sync", com.sadad.app.testing.STORE_A in asked)
    }
  }

  @Test
  fun undoInsideTheWindowQueuesNothing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("8")
      model.press("5")
      model.chooseNoNote()
      model.save(context)

      assertTrue(pending.undo(pendingEntry()))
      Thread.sleep(600)

      assertEquals(QuickAddStep.PICKER, model.state.value.step)
      assertTrue(store.outbox.snapshot().isEmpty())
    }
  }

  /** Ticket 252: a save counts in the person's summary at once, and «تراجع» takes it back. */
  @Test
  fun aSavedDebtIsInTheSummaryInsideTheWindowAndUndoTakesItBack() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      suspend fun awaitNet(net: Long) =
          withContext(Dispatchers.Default) {
            withTimeout(5_000) {
              while (
                  store.database.contactSummaryDao().all().single { it.contactId == contact }.net !=
                      net
              ) delay(20)
            }
          }
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("8")
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      val entry = pendingEntry()

      awaitNet(8_500)
      assertTrue(store.outbox.queued().isEmpty())

      assertTrue(pending.undo(entry))
      awaitNet(0)
    }
  }

  @Test
  fun aSupplierDebtIsQueuedPayable() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("مخبز الأمل", kind = ContactKind.SUPPLIER)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("3")
      model.press("0")
      model.press("0")
      assertEquals("سجّل ₪300 لمخبز الأمل", model.sentence(context))
      model.chooseNoNote()
      model.save(context)
      store.awaitOutbox(1)

      val payload = store.outbox.snapshot().single().command.payload() as DebtCreate
      assertEquals(Direction.PAYABLE, payload.direction)
      assertEquals(Cents(30_000), payload.amountCents)
    }
  }

  @Test
  fun aPaymentAgainstTwoOpenDebtsQueuesTwoPartsOldestFirst() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val older = fixture.openDebt(contact, 10_000)
      val newer = fixture.openDebt(contact, 5_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)
      model.toPayment()
      model.press("1")
      model.press("2")
      model.press("0")
      assertEquals("سجّل دفعة ₪120 من خالد", model.sentence(context))
      model.save(context)
      store.awaitOutbox(2)

      val payloads = store.outbox.snapshot().map { it.command.payload() as PaymentCreate }
      assertEquals(
          "a payment without a credit stays independent",
          listOf(emptyList<String>(), emptyList()),
          store.outbox.snapshot().map { it.command.dependsOn },
      )
      assertEquals(listOf(older, newer), payloads.map { it.debtId })
      assertEquals(listOf(Cents(10_000), Cents(2_000)), payloads.map { it.amountCents })
      assertEquals(CommandType.PAYMENT_CREATE, store.outbox.snapshot().first().type)
    }
  }

  @Test
  fun aSupplierPaymentSavesAgainstThePayableBalance() = runTest {
    TestGraph.signedIn().use { fixture ->
      val supplier = fixture.settledContact("مخبز الأمل", kind = ContactKind.SUPPLIER)
      val debt = fixture.openDebt(supplier, 10_000, Direction.PAYABLE)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model()
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.pick(supplier)
      model.toPayment()
      model.state.first { it.overBalance == Cents(10_000) }

      model.press("1")
      model.press("0")
      model.press("0")

      val state = model.state.value
      assertEquals(Cents(10_000), state.overBalance)
      assertTrue("a supplier payment inside the payable balance can be saved", state.canSave)

      model.save(context)
      store.awaitOutbox(1)

      val payload = store.outbox.snapshot().single().command.payload() as PaymentCreate
      assertEquals(debt, payload.debtId)
      assertEquals(Cents(10_000), payload.amountCents)
    }
  }

  @Test
  fun aPaymentAboveTheOpenBalanceBecomesCreditAndThePreviewSaysSo() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      fixture.openDebt(contact, 25_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.pick(contact)
      model.toPayment()
      model.state.first { it.overBalance == Cents(25_000) }

      for (key in listOf("5", "0", "0")) model.press(key)

      assertEquals(
          "يسدد الدين ₪ 250، ويصبح رصيد \u2066₪ +250\u2069",
          model.preview(context),
      )
      assertTrue("a customer's overpayment is accepted", model.state.value.canSave)

      model.save(context)
      store.awaitOutbox(2)

      val rows = store.outbox.snapshot()
      assertEquals(
          listOf(CommandType.PAYMENT_CREATE, CommandType.DEBT_CREATE),
          rows.map { it.type },
      )
      val payment = rows[0].command.payload() as PaymentCreate
      assertEquals(Cents(25_000), payment.amountCents)
      val credit = rows[1].command.payload() as DebtCreate
      assertEquals(contact, credit.contactId)
      assertEquals(Direction.PAYABLE, credit.direction)
      assertEquals(Cents(25_000), credit.amountCents)
      assertEquals(DebtOrigin.OVERPAYMENT, credit.origin)
      assertEquals(
          "the server must refuse the credit with its payment",
          listOf(rows[0].operationId),
          rows[1].command.dependsOn,
      )
    }
  }

  @Test
  fun aPaymentOnAZeroBalanceKeepsTheOwnersNoteOnItsCredit() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded && it.people.any { person -> person.id == contact } }
      model.pick(contact)
      model.toPayment()
      for (key in listOf("3", "0", "0")) model.press(key)
      model.onNoteChange("دفع عن أخيه")

      model.save(context)
      store.awaitOutbox(1)

      val rows = store.outbox.snapshot()
      assertEquals(listOf(CommandType.DEBT_CREATE), rows.map { it.type })
      val credit = rows.single().command.payload() as DebtCreate
      assertEquals(DebtOrigin.OVERPAYMENT, credit.origin)
      assertEquals("دفع عن أخيه", credit.note)
      assertEquals("nothing to depend on", emptyList<String>(), rows.single().command.dependsOn)
    }
  }

  @Test
  fun anOverpaymentChainsItsPartsSoARefusedOneTakesTheCreditWithIt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      // Both Debts are still queued, so each part also waits for its own Debt.
      val store = checkNotNull(fixture.graph.current.value)
      store.seedDebt(contact, Direction.RECEIVABLE, Cents(10_000))
      store.seedDebt(contact, Direction.RECEIVABLE, Cents(5_000))
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.pick(contact)
      model.toPayment()
      model.state.first { it.overBalance == Cents(15_000) }
      for (key in listOf("2", "0", "0")) model.press(key)

      model.save(context)
      store.awaitOutbox(5)

      val rows = store.outbox.snapshot()
      val (first, second, one, two, credit) = rows.map { it.operationId }
      val dependsOn = rows.associate { it.operationId to it.command.dependsOn.toSet() }
      assertEquals(setOf(first), dependsOn[one])
      assertEquals(setOf(one, second), dependsOn[two])
      assertEquals(setOf(two), dependsOn[credit])
    }
  }

  @Test
  fun anOverpaymentOfMoreDebtsThanTheServersDependencyCapStillChains() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = java.util.UUID.nameUUIDFromBytes("many".toByteArray()).toString()
      val debts =
          (1..101).map { index ->
            Events.accepted(
                Commands.debtCreate(
                    Events.origin,
                    Events.at(1),
                    contactId = contact,
                    direction = Direction.RECEIVABLE,
                    amount = Cents(100),
                    entityId = java.util.UUID.randomUUID().toString(),
                ),
                index + 1L,
            )
          }
      val person =
          Events.accepted(
              Commands.contactCreate(
                  Events.origin,
                  Events.at(0),
                  name = "خالد",
                  entityId = contact,
              ),
              1,
          )
      fixture.seed { applyPage(Events.page(listOf(person) + debts)) }
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.pick(contact)
      model.toPayment()
      model.state.first { it.overBalance == Cents(10_100) }
      for (key in listOf("2", "0", "0")) model.press(key)

      model.save(context)
      store.awaitOutbox(102)

      val rows = store.outbox.snapshot()
      assertEquals(CommandType.DEBT_CREATE, rows.last().type)
      assertEquals(
          listOf(emptyList<String>()) + rows.dropLast(1).map { listOf(it.operationId) },
          rows.map { it.command.dependsOn },
      )
    }
  }

  @Test
  fun aDebtIsPaidFromTheCreditHeldAndThePreviewSaysWhatIsLeft() = runTest {
    TestGraph.signedIn().use { fixture ->
      val (contact, credit) = fixture.creditFor("خالد", 25_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded && it.people.any { person -> person.id == contact } }
      model.pick(contact)

      for (key in listOf("1", "0", "0")) model.press(key)

      assertEquals("يُخصم من رصيده ₪ 100، ويصبح رصيد \u2066₪ +150\u2069", model.preview(context))

      model.chooseNoNote()
      model.save(context)
      store.awaitOutbox(2)

      val rows = store.outbox.snapshot()
      assertEquals(
          listOf(CommandType.DEBT_CREATE, CommandType.DEBT_OFFSET),
          rows.map { it.type },
      )
      val debt = rows[0].command.payload() as DebtCreate
      assertEquals(Direction.RECEIVABLE, debt.direction)
      assertEquals(Cents(10_000), debt.amountCents)

      val offset = rows[1].command.payload() as DebtOffset
      assertEquals("the new Debt is the one settled", rows[0].entityId, offset.receivableDebtId)
      assertEquals("the credit pays for it", credit, offset.payableDebtId)
      assertEquals(Cents(10_000), offset.amountCents)
      assertEquals(
          "the offset waits for the Debt it settles",
          listOf(rows[0].operationId),
          rows[1].command.dependsOn,
      )
    }
  }

  /**
   * Debt 100, then 60 and 60 inside one undo window: the second is built on what the first left.
   */
  @Test
  fun aSecondPaymentInsideTheWindowPaysWhatIsLeftAndKeepsTheRestAsCredit() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val debt = fixture.openDebt(contact, 10_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded && it.people.isNotEmpty() }

      model.payAndHold(contact, "60")
      model.payAndHold(contact, "60")
      pending.commitAll()

      store.awaitOutbox(3)
      assertEquals(
          listOf(debt to 6_000L, debt to 4_000L, null to 2_000L),
          store.paidParts(),
      )
    }
  }

  @Test
  fun aLargerSecondPaymentInsideTheWindowLeavesTheRightCredit() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val debt = fixture.openDebt(contact, 10_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded && it.people.isNotEmpty() }

      model.payAndHold(contact, "60")
      model.payAndHold(contact, "150")
      pending.commitAll()

      store.awaitOutbox(3)
      assertEquals(
          listOf(debt to 6_000L, debt to 4_000L, null to 11_000L),
          store.paidParts(),
      )
    }
  }

  /** 100 owed, 60 held: what the screen says before the second save is already about 40. */
  @Test
  fun choosingAPersonAgainShowsWhatTheirHeldPaymentLeaves() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      fixture.openDebt(contact, 10_000)
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.payAndHold(contact, "60")

      model.pick(contact)
      model.toPayment()
      model.assertFortyIsLeft()
    }
  }

  @Test
  fun startingFromTheContactPageShowsWhatTheirHeldPaymentLeaves() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      fixture.openDebt(contact, 10_000)
      val first = fixture.model(undoWindowMs = 60_000)
      first.state.first { it.loaded && it.people.isNotEmpty() }
      first.payAndHold(contact, "60")

      val second =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  contact,
                  true,
                  SavedStateHandle(),
                  pending,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      second.assertFortyIsLeft()
    }
  }

  private suspend fun QuickAddViewModel.assertFortyIsLeft() {
    val state = state.first { it.overBalance == Cents(4_000) }
    assertEquals(Cents(4_000), state.selected?.net)
    for (key in "50") press(key.toString())
    assertEquals(
        "يسدد الدين ₪ 40، ويصبح رصيد \u2066₪ +10\u2069",
        preview(context),
    )
  }

  /**
   * After a ledger reset only the queue names a new person; their Debt must still wait for them.
   */
  @Test
  fun aPersonOnlyTheQueueNamesIsReadBeforeTheFirstPage() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val added = store.repository.addContact("منى", null, null, null, null).getOrThrow()
      store.store.reset()

      val view = fixture.graph.quickAddSource().personView(added)
      assertEquals(listOf(added), view?.contacts?.filter { it.pending }?.map { it.id })
    }
  }

  /** A draft is dropped by this answer, from the held write until the server's page and after. */
  @Test
  fun anEntryIsRecordedFromItsHeldWriteOn() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val source = fixture.graph.quickAddSource()
      val debt =
          Commands.debtCreate(
              checkNotNull(store.origin()),
              Instant.now(),
              contact,
              Direction.RECEIVABLE,
              Cents(4_000),
          )
      assertEquals(false, source.isRecorded(debt.entityId))

      store.outbox.hold(listOf(debt))
      assertEquals("held", true, source.isRecorded(debt.entityId))

      store.outbox.release(listOf(debt.operationId))
      fixture.settleAll()
      store.outbox.compact(store.store::present)
      assertTrue(store.outbox.snapshot().isEmpty())
      assertEquals("confirmed", true, source.isRecorded(debt.entityId))
      assertFalse(checkNotNull(source.open()).hold(listOf(debt), debt.entityId))
    }
  }

  /** A repeat has its own operation id, so only the entry's id can tell it from a new entry. */
  @Test
  fun aHeldEntryRefusesARepeatUntilItIsRejected() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val source = fixture.graph.quickAddSource()
      val quick = checkNotNull(source.open())
      val entryId = java.util.UUID.randomUUID().toString()
      fun debt() =
          Commands.debtCreate(
              checkNotNull(store.origin()),
              Instant.now(),
              contact,
              Direction.RECEIVABLE,
              Cents(4_000),
              entityId = entryId,
          )
      val first = debt()

      assertTrue(quick.hold(listOf(first), entryId))
      assertFalse("the repeat", quick.hold(listOf(debt()), entryId))
      assertEquals(1, store.outbox.snapshot().size)

      store.outbox.release(listOf(first.operationId))
      store.outbox.settle(
          listOf(
              com.sadad.app.data.ledger.receiptOf(
                  first,
                  com.sadad.ledger.ReceiptStatus.REJECTED,
                  "invalid_input",
              )
          )
      )
      assertEquals("rejected", false, source.isRecorded(entryId))
      store.outbox.dismiss(first.operationId)
      assertEquals("dismissed", false, source.isRecorded(entryId))
      assertTrue(quick.hold(listOf(debt()), entryId))
    }
  }

  /** «استلام دفعة» on the Contact page opens a new Quick Add over the same undo window. */
  @Test
  fun aSecondPaymentFromTheContactPageAlsoCountsTheHeldFirst() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val debt = fixture.openDebt(contact, 10_000)
      val store = checkNotNull(fixture.graph.current.value)
      val first = fixture.model(undoWindowMs = 60_000)
      first.state.first { it.loaded && it.people.isNotEmpty() }
      first.payAndHold(contact, "60")

      val second =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  contact,
                  true,
                  SavedStateHandle(),
                  pending,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      second.state.first { it.selected?.id == contact }
      for (key in "60") second.press(key.toString())
      second.save(context)
      second.state.first { it.step == QuickAddStep.PICKER }
      pending.commitAll()

      store.awaitOutbox(3)
      assertEquals(
          listOf(debt to 6_000L, debt to 4_000L, null to 2_000L),
          store.paidParts(),
      )
    }
  }

  @Test
  fun choosingADifferentPersonKeepsTheUndoOffer() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val other = fixture.settledContact("سارة")
      fixture.openDebt(contact, 10_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded && it.people.size == 2 }
      model.payAndHold(contact, "60")
      val entry = pendingEntry()

      model.pick(other)

      assertTrue(pending.undo(entry))
      // The rows are deleted from another coroutine.
      val deadline = System.currentTimeMillis() + 5_000
      while (store.outbox.snapshot().isNotEmpty() && System.currentTimeMillis() < deadline) {
        Thread.sleep(10)
      }
      assertTrue(store.outbox.snapshot().isEmpty())
    }
  }

  /** Somebody new, saved with a first Debt that is still held, is chosen again from the picker. */
  @Test
  fun aHeldNewPersonChosenAgainGetsTheirSecondDebtAfterTheFirst() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded }
      model.onQueryChange("منى")
      model.addNewPerson()
      model.confirmNewPerson(context)
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      pendingEntry()
      val picker = model.state.first { it.step == QuickAddStep.PICKER }
      val id = checkNotNull(picker.recentId)
      assertEquals("the new person is in the picker at once", id, picker.people.firstOrNull()?.id)

      model.pick(id)
      model.press("7")
      model.chooseNoNote()
      model.save(context)
      model.state.first { it.step == QuickAddStep.PICKER }
      pending.commitAll()

      store.awaitOutbox(3)
      val rows = store.outbox.snapshot()
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE, CommandType.DEBT_CREATE),
          rows.map { it.type },
      )
      assertEquals(listOf(rows[0].operationId), rows[2].command.dependsOn)
      assertEquals(id, (rows[2].command.payload() as DebtCreate).contactId)
    }
  }

  private suspend fun QuickAddViewModel.payAndHold(contact: String, amount: String) {
    pick(contact)
    toPayment()
    for (key in amount) press(key.toString())
    save(context)
    state.first { it.step == QuickAddStep.PICKER }
  }

  /** Each queued Payment's Debt and cents, in queue order; a credit has no Debt it pays. */
  private suspend fun com.sadad.app.data.session.StoreScope.paidParts(): List<Pair<String?, Long>> =
      outbox.snapshot().map { row ->
        when (val payload = row.command.payload()) {
          is PaymentCreate -> payload.debtId to payload.amountCents.value
          is DebtCreate -> null to payload.amountCents.value
          else -> error("unexpected ${row.type}")
        }
      }

  @Test
  fun aSupplierPaymentAboveTheBalanceIsStillRefused() = runTest {
    TestGraph.signedIn().use { fixture ->
      val supplier = fixture.settledContact("مخبز الأمل", kind = ContactKind.SUPPLIER)
      fixture.openDebt(supplier, 10_000, Direction.PAYABLE)
      val model = fixture.model()
      model.state.first { it.loaded && it.people.isNotEmpty() }
      model.pick(supplier)
      model.toPayment()
      model.state.first { it.overBalance == Cents(10_000) }

      for (key in listOf("1", "2", "0")) model.press(key)

      assertFalse("no supplier credit in this ticket", model.state.value.canSave)
    }
  }

  @Test
  fun fiveThousandAsksForConfirmationAndFourNineNineNineNinetyNineDoesNot() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)

      for (key in listOf("4", "9", "9", "9", ".", "9", "9")) model.press(key)
      model.chooseNoNote()
      model.save(context)
      pendingEntry()

      model.state.first { it.step == QuickAddStep.PICKER }
      model.pick(contact)
      for (key in listOf("5", "0", "0", "0")) model.press(key)
      model.chooseNoNote()
      model.save(context)

      assertEquals(Cents(500_000), model.state.value.anomaly)
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      // The 4,999.99 entry is recorded when its window ends; the 5,000 one is still waiting for
      // its confirmation and adds nothing.
      store.awaitOutbox(1)
      Thread.sleep(600)
      assertEquals(1, store.outbox.snapshot().size)
    }
  }

  @Test
  fun withoutPermissionToRegisterPaymentsThereIsNoPaymentMode() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      fixture.limitPermissions(mapOf("registerPayments" to false))
      val model = fixture.model()
      model.state.first { it.loaded && it.restricted }
      model.pick(contact)

      model.toPayment()

      assertFalse(model.state.value.payment)
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertTrue(store.outbox.snapshot().isEmpty())
    }
  }

  @Test
  fun withoutNetworkOrLeaseASaveStillQueues() = runTest {
    var online = true
    TestGraph.signedIn(online = { online }).use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      online = false
      assertFalse(store.offlineAllowed())
      val model = fixture.model(undoWindowMs = 50)
      assertFalse(
          "a lapsed lease must not block the keypad",
          model.state.first { it.loaded }.blocked,
      )
      model.pick(contact)
      model.press("4")
      model.press("0")

      model.chooseNoNote()
      assertTrue(model.state.value.canSave)
      model.save(context)
      store.awaitOutbox(1)

      assertEquals(
          Cents(4_000),
          (store.outbox.snapshot().single().command.payload() as DebtCreate).amountCents,
      )
    }
  }

  @Test
  fun anUnapprovedDeviceStillMayNotSave() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val account = checkNotNull(fixture.graph.accounts.accounts.first().firstOrNull())
      fixture.graph.accounts.update(account.storeUserId) {
        it.copy(installation = StoredInstallation("revoked", 1, emptyMap()))
      }
      val model = fixture.model()
      model.state.first { it.loaded && it.blocked }
      model.pick(contact)
      model.press("4")

      assertFalse(model.state.value.canSave)
    }
  }

  @Test
  fun aDebtCarriesTheDueDateAndNoteTheChipsSet() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded }
      model.pick(contact)
      model.onDueDateChange("2026-11-01")
      model.onNoteChange("بضاعة")
      model.press("4")
      model.press("0")
      model.save(context)
      store.awaitOutbox(1)

      val payload = store.outbox.snapshot().single().command.payload() as DebtCreate
      assertEquals("2026-11-01", payload.dueDate)
      assertEquals("بضاعة", payload.note)
    }
  }

  @Test
  fun undoAfterTheWindowCannotQueueTheSameEntryTwice() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("7")
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      val lastEntry = pending.current.first { it != null }
      store.awaitOutbox(1)

      // The window has ended: the entry is queued and a late «تراجع» must not touch it.
      assertFalse(pending.undo(checkNotNull(lastEntry)))
      model.save(context)
      Thread.sleep(300)

      assertEquals(1, store.outbox.snapshot().size)
    }
  }

  @Test
  fun aSecondSaveInsideTheWindowQueuesTheFirstAtOnce() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      // Longer than the test will wait, so only the second save can have queued the first.
      val model = fixture.model(undoWindowMs = 60_000)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("4")
      model.press("0")
      model.chooseNoNote()
      model.save(context)
      val first = pendingEntry()
      model.state.first { it.step == QuickAddStep.PICKER }
      model.pick(contact)
      model.press("9")
      model.chooseNoNote()
      model.save(context)
      pending.current.first { it != null && it !== first }

      // awaitOutbox wants every row queued; the second is still held here.
      val deadline = System.currentTimeMillis() + 5_000
      while (
          store.outbox.snapshot().none { it.state == OutboxState.QUEUED } &&
              System.currentTimeMillis() < deadline
      ) {
        Thread.sleep(10)
      }
      Thread.sleep(300)
      val rows = store.outbox.snapshot()
      assertEquals(listOf(OutboxState.QUEUED, OutboxState.HELD), rows.map { it.state })
      assertEquals(Cents(4_000), (rows.first().command.payload() as DebtCreate).amountCents)
    }
  }

  @Test
  fun theEntrySurvivesTheLockTeardownInsideTheUndoWindow() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 300)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("6")
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      pendingEntry()

      // What LockGate does when it swaps content() for UnlockScreen: the NavHost leaves
      // composition and its NavBackStackEntry ViewModelStore is cleared. feature/lock belongs to
      // #111 (ticket 87), so this drives the teardown the lock performs, not the lock itself.
      model.viewModelScope.cancel()
      Thread.sleep(1_000)

      val row = store.outbox.snapshot().single()
      assertEquals(CommandType.DEBT_CREATE, row.type)
      val payload = row.command.payload() as DebtCreate
      assertEquals(contact, payload.contactId)
      assertEquals(Cents(6_500), payload.amountCents)
    }
  }

  @Test
  fun switchingFromANewlySavedPersonToAnExistingOneKeepsPaymentMode() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val debt = fixture.openDebt(contact, 10_000)
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 300)
      model.state.first { it.loaded }

      val added = store.repository.addContact("New customer", null, null, null, null).getOrThrow()
      model.state.first { it.people.any { person -> person.id == added } }
      model.pick(added)
      model.backToPicker()
      model.clearQuery()
      model.pick(contact)
      model.toPayment()
      model.press("1")
      model.press("0")
      model.press("0")
      model.save(context)
      store.awaitOutbox(2)

      val row = store.outbox.snapshot().last()
      assertEquals(
          "the mode on screen decides, not the previous contact",
          CommandType.PAYMENT_CREATE,
          row.type,
      )
      assertEquals(debt, (row.command.payload() as PaymentCreate).debtId)
    }
  }

  @Test
  fun undoingTheDebtKeepsTheSeparatelySavedPersonAndNextSaveDependsOnIt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 300)
      model.state.first { it.loaded }

      val added = store.repository.addContact("New customer", null, null, null, null).getOrThrow()
      model.state.first { it.people.any { person -> person.id == added } }
      model.pick(added)
      model.press("5")
      model.press("0")
      model.press("0")
      model.chooseNoNote()
      model.save(context)

      assertTrue(pending.undo(pendingEntry()))

      // The undo deletes the held debt off the main thread.
      val deadline = System.currentTimeMillis() + 5_000
      while (store.outbox.snapshot().size > 1 && System.currentTimeMillis() < deadline) {
        Thread.sleep(10)
      }
      assertEquals(CommandType.CONTACT_CREATE, store.outbox.snapshot().single().type)
      // Undo removes only the debt; the separately saved person remains queued.
      model.state.first { it.step == QuickAddStep.PICKER }
      model.pick(added)
      model.press("5")
      model.press("0")
      model.press("0")
      model.chooseNoNote()
      model.save(context)
      store.awaitOutbox(2)

      val rows = store.outbox.snapshot()
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE),
          rows.map { it.type },
      )
      assertEquals(
          "the debt names the contact that carries it",
          listOf(rows.first().operationId),
          rows.last().command.dependsOn,
      )
    }
  }

  @Test
  fun aPersonsLastActivityIsTheirLatestPaymentWhenNewerThanTheirLatestDebt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val sami = Commands.contactCreate(Events.origin, Events.at(0), name = "سامي")
      val huda = Commands.contactCreate(Events.origin, Events.at(0), name = "هدى")
      val samiDebt =
          Commands.debtCreate(
              Events.origin,
              Events.at(1),
              sami.entityId,
              Direction.RECEIVABLE,
              Cents(10_000),
          )
      val hudaDebt =
          Commands.debtCreate(
              Events.origin,
              Events.at(2),
              huda.entityId,
              Direction.RECEIVABLE,
              Cents(5_000),
          )
      val samiPayment =
          Commands.paymentCreate(
              Events.origin,
              Events.at(3),
              samiDebt.entityId,
              Cents(4_000),
              PaymentMethod.CASH,
          )
      val hudaLater =
          Commands.debtCreate(
              Events.origin,
              Events.at(4),
              huda.entityId,
              Direction.RECEIVABLE,
              Cents(1_000),
          )
      fixture.seed {
        applyPage(
            Events.page(
                listOf(sami, huda, samiDebt, hudaDebt, samiPayment, hudaLater).mapIndexed { i, c ->
                  Events.accepted(c, i + 1L)
                }
            )
        )
      }
      val model = fixture.model()

      val people = model.state.first { it.loaded && it.people.size == 2 }.people
      val last = people.associate { it.id to it.lastActivity }

      assertEquals(Events.at(3), last[sami.entityId])
      assertEquals(Events.at(4), last[huda.entityId])
    }
  }

  @Test
  fun thePickerReadsTheSummaryRowsAndNeverWaitsForAWholeView() = runBlocking {
    val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val source =
        object : QuickAddSource {
          override val summaries =
              MutableStateFlow(
                  listOf(
                      summaryRow("0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d", "خالد", 15_000, 15_000, 2),
                      summaryRow("1b2c3d4e-5f6a-4b7c-8d8e-9f0a1b2c3d4e", "سارة", 0, 0, 1),
                  )
              )
          override val summaryReady = MutableStateFlow(true)
          override val permissions = flowOf(emptyMap<String, Boolean>())
          override val blocked = flowOf(false)

          override suspend fun isRecorded(entryId: String) = false

          override fun open(): QuickAddStore =
              object : QuickAddStore {
                override val jobs = jobs

                override fun origin() = Events.origin

                override fun isOnline() = true

                override suspend fun hold(
                    commands: List<com.sadad.ledger.LedgerCommand>,
                    entryId: String,
                ) = true

                override suspend fun release(operationIds: List<String>) {}

                override suspend fun discard(operationIds: List<String>) {}
              }
        }
    try {
      kotlinx.coroutines.withTimeout(5_000) {
        val model = QuickAddViewModel(source, null, false, SavedStateHandle(), PendingEntries(100))

        val state = model.state.first { it.loaded }

        assertEquals(listOf("خالد", "سارة"), state.people.map { it.name })
        assertEquals(Cents(15_000), state.people.first().net)

        model.pick("0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d")
        model.toPayment()
        model.state.first { it.overBalance == Cents(15_000) }
        assertEquals(Cents(15_000), model.state.value.overBalance)
      }
    } finally {
      jobs.cancel()
    }
  }

  @Test
  fun aDebtNeedsANoteOrDeliberateNoNoteWhileAPaymentDoesNot() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.model(undoWindowMs = 50)
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("8")
      model.press("5")

      assertFalse(
          "a Debt without a note or «بدون بيان» cannot be saved",
          model.state.value.canSave,
      )
      model.save(context)
      assertTrue("the refused save queues nothing", store.outbox.snapshot().isEmpty())

      model.chooseNoNote()
      assertTrue("«بدون بيان» is a deliberate empty note", model.state.value.canSave)
      model.save(context)
      store.awaitOutbox(1)
      val debt = store.outbox.snapshot().single().command.payload() as DebtCreate
      assertEquals("«بدون بيان» is stored as an empty note", null, debt.note)

      // A Payment's note stays optional.
      model.state.first { it.step == QuickAddStep.PICKER }
      model.pick(contact)
      model.toPayment()
      model.press("1")
      model.press("0")
      assertTrue("a Payment needs no note", model.state.value.canSave)
    }
  }

  @Test
  fun frequentItemsSetAndAppendTheNoteAndTheSentenceNamesIt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val model = fixture.model()
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("2")
      model.press("5")

      model.tapFrequentItem("خبز")
      assertEquals("خبز", model.state.value.note)
      assertTrue(model.state.value.canSave)
      model.tapFrequentItem("حليب")
      assertEquals("خبز، حليب", model.state.value.note)
      model.tapFrequentItem("خبز")
      assertEquals("the same item is not added twice", "خبز، حليب", model.state.value.note)
      assertEquals("سجّل ₪25 على خالد: خبز، حليب", model.sentence(context))

      model.chooseNoNote()
      assertEquals("", model.state.value.note)
      assertTrue(model.state.value.noNote)
      assertEquals("سجّل ₪25 على خالد", model.sentence(context))

      // Picking an item again replaces the deliberate empty note with that item.
      model.tapFrequentItem("خبز")
      assertFalse(model.state.value.noNote)
      assertEquals("خبز", model.state.value.note)
    }
  }

  @Test
  fun theNoteChoiceIsKeptForProcessDeathAndClearedWithTheEntry() = runTest {
    TestGraph.signedIn().use { fixture ->
      val contact = fixture.settledContact("خالد")
      val saved = SavedStateHandle()
      val model =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  null,
                  false,
                  saved,
                  PendingEntries(100),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      model.state.first { it.loaded }
      model.pick(contact)
      model.press("5")
      model.chooseNoNote()
      // The write to the handle can run on another thread here, so it is waited for.
      saved.getStateFlow<Boolean?>("quickadd:no-note", null).first { it == true }

      val again =
          QuickAddViewModel(
                  fixture.graph.quickAddSource(),
                  null,
                  false,
                  saved,
                  PendingEntries(100),
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      val restored = again.state.first { it.loaded }
      assertTrue("the process-death state keeps «بدون بيان»", restored.noNote)
      again.pick(contact)
      assertTrue(again.state.value.noNote)
      again.press("5")
      assertTrue(again.state.value.canSave)
      again.chooseNoNote()
      again.requestRestart()
      again.confirmRestart()
      saved.getStateFlow<Boolean?>("quickadd:no-note", null).first { it == false }
      assertFalse(again.state.value.noNote)
    }
  }

  private fun summaryRow(
      id: String,
      name: String,
      net: Long,
      openReceivable: Long,
      atHours: Int,
  ): ContactSummaryEntity {
    val at = Events.at(atHours)
    return ContactSummaryEntity(
        contactId = id,
        name = name,
        phone = "0599000000",
        kind = ContactKind.CUSTOMER,
        category = "",
        pending = false,
        createdAt = at,
        net = net,
        openReceivable = openReceivable,
        openPayable = 0,
        earliestOpenDue = null,
        lastEntryAt = at,
        searchKey = PersonSearch.normalize(name),
    )
  }

  private suspend fun TestGraph.settledContact(
      name: String,
      phone: String? = null,
      kind: ContactKind = ContactKind.CUSTOMER,
  ): String =
      checkNotNull(graph.current.value)
          .repository
          .addContact(name, phone, null, null, null, kind)
          .getOrThrow()
          .also { settleAll() }

  private suspend fun TestGraph.openDebt(
      contactId: String,
      cents: Long,
      direction: Direction = Direction.RECEIVABLE,
  ): String =
      checkNotNull(graph.current.value).seedDebt(contactId, direction, Cents(cents)).also {
        settleAll()
      }

  /**
   * A Contact holding [cents] of credit: the excess of an earlier payment, as `apply_one` stores
   * it.
   */
  private suspend fun TestGraph.creditFor(name: String, cents: Long): Pair<String, String> {
    val contact = java.util.UUID.nameUUIDFromBytes("credit-$name".toByteArray()).toString()
    val credit = java.util.UUID.randomUUID().toString()
    seed {
      applyPage(
          Events.page(
              listOf(
                  Events.accepted(
                      Commands.contactCreate(
                          Events.origin,
                          Events.at(0),
                          name = name,
                          entityId = contact,
                      ),
                      1,
                  ),
                  Events.accepted(
                      Commands.debtCreate(
                          Events.origin,
                          Events.at(1),
                          contactId = contact,
                          direction = Direction.PAYABLE,
                          amount = Cents(cents),
                          note = "رصيد من دفعة زائدة",
                          debtOrigin = DebtOrigin.OVERPAYMENT,
                          entityId = credit,
                      ),
                      2,
                  ),
              )
          )
      )
    }
    return contact to credit
  }

  private suspend fun TestGraph.limitPermissions(permissions: Map<String, Boolean>) {
    val account = checkNotNull(graph.accounts.accounts.first().firstOrNull())
    checkNotNull(graph.current.value)
    graph.accounts.update(account.storeUserId) {
      it.copy(installation = StoredInstallation("active", 1, permissions))
    }
  }

  /**
   * Short, real windows: the commit runs on the store's scope, not the test dispatcher's clock. The
   * screen's scope is registered with the fixture so no collector outlives the database.
   */
  /** The undo window of the last [model]; app-scoped in the app, one per test here. */
  private var pending = PendingEntries(300)

  private fun TestGraph.model(undoWindowMs: Long = 300): QuickAddViewModel {
    pending = PendingEntries(undoWindowMs)
    return QuickAddViewModel(graph.quickAddSource(), null, false, SavedStateHandle(), pending)
        .also { closeWithStore(it.viewModelScope) }
  }

  private suspend fun pendingEntry(): PendingEntries.Entry = pending.current.first { it != null }!!

  /**
   * The outbox is written from another coroutine; polling keeps the assertion about the row. Only
   * queued rows count: a held row is still inside its undo window.
   */
  private suspend fun com.sadad.app.data.session.StoreScope.awaitOutbox(count: Int) {
    suspend fun queued() = outbox.snapshot().count { it.state == OutboxState.QUEUED }
    val deadline = System.currentTimeMillis() + 5_000
    while (queued() < count && System.currentTimeMillis() < deadline) {
      Thread.sleep(10)
    }
    assertEquals(count, queued())
    assertEquals(count, outbox.snapshot().size)
  }
}
