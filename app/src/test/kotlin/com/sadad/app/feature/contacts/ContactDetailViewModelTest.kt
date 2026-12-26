package com.sadad.app.feature.contacts

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.db.Events
import com.sadad.app.data.ledger.OutboxRow
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.ledger.Refusal
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.people.peopleSource
import com.sadad.app.feature.quickadd.PendingEntries
import com.sadad.app.feature.quickadd.QuickAddStore
import com.sadad.app.feature.quickadd.quickAddSource
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedContactPayment
import com.sadad.app.testing.seedDebt
import com.sadad.app.testing.seedPayment
import com.sadad.ledger.Cents
import com.sadad.ledger.CommandType
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.ContactUpdate
import com.sadad.ledger.ContactView
import com.sadad.ledger.DebtCorrect
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import com.sadad.ledger.PaymentReverse
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContactDetailViewModelTest {
  @get:Rule val main = MainDispatcherRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun discardingARejectedDraftRemovesItAndClosesThePage() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val id =
          store.repository
              .addContact(
                  "منى",
                  null,
                  null,
                  null,
                  com.sadad.app.data.ledger.FirstDebt(Cents(4_000)),
              )
              .getOrThrow()
      store.outbox.settle(
          store.outbox.snapshot().map { row ->
            com.sadad.app.data.ledger.receiptOf(
                row.command,
                com.sadad.ledger.ReceiptStatus.REJECTED,
                code =
                    if (row.type == CommandType.CONTACT_CREATE) "contact_limit_reached"
                    else "dependency_rejected",
            )
          }
      )
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      model.state.first { it.syncFailure != null }

      model.askDiscard()
      assertTrue(model.state.first { it.confirmDiscard }.confirmDiscard)
      model.confirmDiscard()

      assertTrue(model.state.first { it.done }.done)
      assertTrue(store.outbox.snapshot().isEmpty())
    }
  }

  @Test
  fun aContactRejectedForTheStoreLimitDoesNotBecomeMissing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val id =
          store.repository
              .addContact(
                  "إبراهيم",
                  null,
                  "زبون",
                  "ملاحظات محفوظة",
                  com.sadad.app.data.ledger.FirstDebt(Cents(25_800), "دين محفوظ"),
              )
              .getOrThrow()
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      model.state.first { it.loaded && !it.missing }
      val rows = store.outbox.snapshot()
      store.outbox.settle(
          rows.map { row ->
            com.sadad.app.data.ledger.receiptOf(
                row.command,
                com.sadad.ledger.ReceiptStatus.REJECTED,
                code =
                    if (row.type == CommandType.CONTACT_CREATE) "contact_limit_reached"
                    else "dependency_rejected",
            )
          }
      )
      val failed = model.state.first { it.missing || it.syncFailure != null }
      assertFalse("the rejected contact must remain as a saved draft", failed.missing)
      assertEquals("إبراهيم", failed.name)
      assertEquals(Cents(25_800), failed.savedDebts.single().amountCents)
      assertEquals(Cents.ZERO, failed.balance)
      assertTrue(failed.movements.isEmpty())
      assertFalse(failed.canDeleteContacts)
      val people =
          com.sadad.app.feature.people.PeopleViewModel(
              fixture.graph.peopleSource(),
              androidx.lifecycle.SavedStateHandle(),
          )
      fixture.closeWithStore(people.viewModelScope)
      val directory =
          people.state.first { it.rows.any { person -> person.id == id && person.syncFailed } }
      assertEquals(Cents.ZERO, directory.rows.single { it.id == id }.net)
      val recreated = ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context)
      fixture.closeWithStore(recreated.viewModelScope)
      assertFalse(recreated.state.first { it.syncFailure != null }.missing)
      val ledger = store.personLedger.wholeView()
      assertTrue(ledger.contacts.none { person -> person.id == id })
      assertEquals(Cents.ZERO, ledger.receivable)
      assertEquals(Cents.ZERO, ledger.confirmedReceivable)
    }
  }

  @Test
  fun theTopBalanceIsTheStoredSummaryIncludingAQueuedEntry() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val person = contact("سامي", contactId(1), minute = 0)
      fixture.seedCommands(listOf(person, debt(person.entityId, amount = 10_000, minute = 1)))
      val summaries = store.database.contactSummaryDao()
      // Numbers no sum of the Debts gives: only the stored row can put them on the page.
      summaries.upsert(summaries.all().map { it.copy(openReceivable = 7_700, openPayable = 300) })

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      val stored = model.state.first { it.loaded }
      assertEquals(Cents(7_700), stored.balance)
      assertEquals(Cents(300), stored.payable)

      store.seedDebt(person.entityId, amount = Cents(4_000))

      val queued = model.state.first { it.movements.size == 2 && it.balance == Cents(14_000) }
      assertEquals(Cents.ZERO, queued.payable)
      assertEquals(14_000L, summaries.all().single().openReceivable)
    }
  }

  @Test
  fun theBalanceIsTheSumOfTheRemainingReceivableDebts() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val first = debt(person.entityId, amount = 10_000, minute = 1)
      val second = debt(person.entityId, amount = 4_000, minute = 2)
      val paid = payment(first.entityId, amount = 2_500, minute = 3)
      val payable = debt(person.entityId, amount = 3_000, direction = Direction.PAYABLE, minute = 4)
      fixture.seedCommands(listOf(person, first, second, paid, payable))

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded && it.movements.size == 4 }

      assertEquals(Cents(11_500), state.balance)
      assertEquals(Cents(3_000), state.payable)
      assertEquals("سامي", state.name)
      assertEquals(Direction.PAYABLE, state.movements.first { it.id == payable.entityId }.direction)
      assertEquals(Direction.RECEIVABLE, state.movements.first { it.id == paid.entityId }.direction)
    }
  }

  @Test
  fun theWhatsAppNumberIsTheCodeThenThePhoneWithoutItsZero() = runTest {
    TestGraph.signedIn().use { fixture ->
      val palestine = contact("سامي", contactId(1), phone = "0599123456")
      val israel = contact("هدى", contactId(2), phone = "0599123457", whatsappCode = "972")
      val none = contact("رامي", contactId(3))
      fixture.seedCommands(listOf(palestine, israel, none))

      suspend fun numberOf(id: String): String? {
        val model =
            ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
              fixture.closeWithStore(it.viewModelScope)
            }
        model.state.first { it.loaded }
        return model.whatsAppNumber()
      }

      assertEquals("970599123456", numberOf(palestine.entityId))
      assertEquals("972599123457", numberOf(israel.entityId))
      assertNull(numberOf(none.entityId))
    }
  }

  @Test
  fun changingTheCodeFromTheMenuQueuesOneContactEditThatKeepsEverythingElse() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person =
          contact(
              "مخبز الأمل",
              contactId(1),
              phone = "0599123456",
              kind = ContactKind.SUPPLIER,
              note = "التوريد كل أحد",
          )
      fixture.seedCommands(listOf(person))
      val model = detailModel(fixture, person.entityId)
      model.state.first { it.loaded }

      model.askCode()
      model.state.first { it.codeQuestion != null }
      // From the menu nothing opens afterwards.
      assertNull(model.chooseCode("972"))

      val edit = awaitOutbox(fixture, 1).single().command.payload() as ContactUpdate
      assertEquals("مخبز الأمل", edit.name)
      assertEquals("0599123456", edit.phone)
      assertEquals("التوريد كل أحد", edit.note)
      assertEquals(ContactKind.SUPPLIER, edit.kind)
      assertEquals("972", edit.whatsappCode)
      // Before any sync the page already dials the picked code.
      model.state.first { it.whatsappCode == "972" }
      assertEquals("972599123456", model.remind())

      // And going back is an edit of its own, not «the code it already had».
      model.askCode()
      model.state.first { it.codeQuestion != null }
      model.chooseCode("970")
      val back = awaitOutbox(fixture, 2).last().command.payload() as ContactUpdate
      assertEquals("970", back.whatsappCode)
      model.state.first { it.whatsappCode == "970" }
    }
  }

  @Test
  fun theFirstReminderAsksForTheCodeAndTheNextOneDoesNot() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), phone = "0599123456")
      fixture.seedCommands(listOf(person))
      val model = detailModel(fixture, person.entityId)
      model.state.first { it.loaded }

      assertNull(model.remind())
      model.state.first { it.codeQuestion != null }
      model.dismissCode()
      model.state.first { it.codeQuestion == null }
      // Dismissed is not answered: asked again.
      assertNull(model.remind())
      model.state.first { it.codeQuestion != null }

      assertEquals("970599123456", model.chooseCode("970"))
      model.state.first { it.codeQuestion == null }
      // The code it already had needs no edit.
      assertTrue(outboxRows(fixture).isEmpty())

      val again = detailModel(fixture, person.entityId)
      again.state.first { it.loaded }
      assertEquals("970599123456", again.remind())
      assertNull(again.state.value.codeQuestion)
    }
  }

  /** Debug builds end the app on a disk read from the main thread, and this page did one. */
  @Test
  fun thePickedCodesAreNeverReadOnTheMainThread() = runTest {
    val openedOnMain = CopyOnWriteArrayList<Boolean>()
    val watched =
        object : ContextWrapper(context) {
          override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            openedOnMain += Looper.myLooper() == Looper.getMainLooper()
            return super.getSharedPreferences(name, mode)
          }
        }
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), phone = "0599123456")
      fixture.seedCommands(listOf(person))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, watched)
              .also { fixture.closeWithStore(it.viewModelScope) }
      model.state.first { it.loaded }

      assertNull(model.remind())
      assertEquals("970599123456", model.chooseCode("970"))

      assertEquals(listOf(false, false), openedOnMain)
    }
  }

  @Test
  fun aChosen972IsNeverAskedAbout() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("هدى", contactId(1), phone = "0599123456", whatsappCode = "972")
      fixture.seedCommands(listOf(person))
      val model = detailModel(fixture, person.entityId)
      model.state.first { it.loaded }

      assertEquals("972599123456", model.remind())
    }
  }

  @Test
  fun aRefusedCodeChangeSaysWhyAndOpensNothing() = runTest {
    val offline = context.getString(R.string.contacts_code_offline)
    val failed = context.getString(R.string.contacts_code_failed)
    val cases =
        listOf(
            Refusal.OnlineOnly to offline,
            Refusal.OfflineNotAllowed to offline,
            Refusal.Invalid("رقم غير صالح") to "رقم غير صالح",
            Refusal.Unknown to failed,
        )
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), phone = "0599123456")
      fixture.seedCommands(listOf(person))
      val real = fixture.graph.contactDetailSource()
      for ((refusal, sentence) in cases) {
        val source =
            object : ContactDetailSource by real {
              override fun open(): ContactDetailStore =
                  object : ContactDetailStore by checkNotNull(real.open()) {
                    override suspend fun setWhatsAppCode(contact: ContactView, code: String) =
                        Result.failure<Unit>(refusal)
                  }
            }
        val model =
            ContactDetailViewModel(source, person.entityId, context).also {
              fixture.closeWithStore(it.viewModelScope)
            }
        model.state.first { it.loaded }
        assertNull(model.remind())
        model.state.first { it.codeQuestion != null }

        assertNull("$refusal", model.chooseCode("972"))

        assertEquals("$refusal", sentence, model.state.first { it.error != null }.error)
        assertEquals("970", model.state.value.whatsappCode)
      }
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  /** A new person and their first Debt saved in Quick Add, still inside the undo window. */
  private suspend fun TestGraph.holdNewPerson(
      pending: PendingEntries,
      releaseError: Exception? = null,
  ): String {
    val real = checkNotNull(graph.quickAddSource().open())
    val origin = checkNotNull(real.origin())
    val person = Commands.contactCreate(origin, Instant.now(), "منى")
    val debt =
        Commands.debtCreate(
            origin,
            Instant.now(),
            person.entityId,
            Direction.RECEIVABLE,
            Cents(5_000),
            dependsOn = listOf(person.operationId),
        )
    real.hold(listOf(person, debt), debt.entityId)
    val store =
        object : QuickAddStore by real {
          override suspend fun release(operationIds: List<String>) {
            releaseError?.let { throw it }
            real.release(operationIds)
          }
        }
    val ids = listOf(person.operationId, debt.operationId)
    pending.add(store, person.entityId, ids, "سجّل ₪50 على منى")
    return person.entityId
  }

  @Test
  fun aNewPersonsCodeChangesInsideTheUndoWindow() = runTest {
    TestGraph.signedIn().use { fixture ->
      val pending = PendingEntries(60_000)
      val id = fixture.holdNewPerson(pending)
      val model =
          ContactDetailViewModel(
                  fixture.graph.contactDetailSource(),
                  id,
                  context,
                  pending = pending,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      model.state.first { it.name == "منى" }
      model.askCode()
      model.state.first { it.codeQuestion != null }

      model.chooseCode("972")

      val rows = outboxRows(fixture)
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE, CommandType.CONTACT_UPDATE),
          rows.map { it.type },
      )
      assertTrue(rows.all { it.state == OutboxState.QUEUED })
    }
  }

  @Test
  fun aCodeChangeWaitsWhileTheHeldEntryCannotBeQueued() = runTest {
    TestGraph.signedIn().use { fixture ->
      val pending = PendingEntries(60_000)
      val id = fixture.holdNewPerson(pending, IllegalStateException("disk full"))
      val model =
          ContactDetailViewModel(
                  fixture.graph.contactDetailSource(),
                  id,
                  context,
                  pending = pending,
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      model.state.first { it.name == "منى" }
      model.askCode()
      model.state.first { it.codeQuestion != null }

      assertNull(model.chooseCode("972"))

      assertEquals(
          context.getString(R.string.contacts_code_failed),
          model.state.first { it.error != null }.error,
      )
      assertTrue(outboxRows(fixture).none { it.type == CommandType.CONTACT_UPDATE })
    }
  }

  private fun detailModel(fixture: TestGraph, id: String) =
      ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
        fixture.closeWithStore(it.viewModelScope)
      }

  @Test
  fun onePaymentSettlingTwoDebtsIsOneMovementAndCanBeReversedTogether() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val first = debt(person.entityId, amount = 10_000, minute = 1)
      val second = debt(person.entityId, amount = 5_000, minute = 2)
      fixture.seedCommands(listOf(person, first, second))
      checkNotNull(fixture.graph.current.value).seedContactPayment(person.entityId, Cents(15_000))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val pending = model.state.first { it.loaded && it.balance == Cents.ZERO }
      val queued = pending.movements.single { it.kind == MovementKind.PAYMENT }
      assertTrue(queued.pending)
      assertFalse(queued.canDelete)
      fixture.settleAll()
      val state =
          model.state.first {
            // Not the empty list a sync can show between settling the queue and applying the page.
            it.loaded &&
                it.balance == Cents.ZERO &&
                it.movements.any { row -> row.kind == MovementKind.PAYMENT } &&
                it.movements.none { row -> row.pending }
          }
      val payments = state.movements.filter { it.kind == MovementKind.PAYMENT }
      assertEquals("one 150 payment, not separate 100 and 50 rows", 1, payments.size)
      val row = payments.single()
      assertEquals(Cents(15_000), row.amount)
      assertEquals(2, row.parts.size)
      assertTrue(row.canDelete)
      model.deleteConfirmed(row.id)
      val reversals = awaitOutbox(fixture, 2).map { it.command.payload() as PaymentReverse }
      assertEquals(row.parts.toSet(), reversals.map { it.paymentId }.toSet())
    }
  }

  @Test
  fun reversedPaymentsAreNotListedInTheHistory() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val open = debt(person.entityId, amount = 10_000, minute = 1)
      val paid = payment(open.entityId, amount = 4_000, minute = 2)
      val reversed =
          Commands.paymentReverse(
              Events.origin,
              Events.at(3),
              paid.entityId,
              "خطأ",
              entityId = UUID.randomUUID().toString(),
              operationId = UUID.randomUUID().toString(),
          )
      fixture.seedCommands(listOf(person, open, paid, reversed))
      assertTrue(
          fixture.graph.current.value!!.personLedger.wholeView().payments.any { it.reversed }
      )

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded }

      assertEquals(Cents(10_000), state.balance)
      assertEquals(1, state.movements.size)
      assertEquals(MovementKind.DEBT, state.movements.single().kind)
    }
  }

  @Test
  fun deletingAContactWithAnOpenBalanceAsksToSettleFirstAndQueuesNothing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      fixture.seedCommands(listOf(person, debt(person.entityId, amount = 10_000, minute = 1)))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      model.state.first { it.loaded && it.balance == Cents(10_000) }

      model.requestDelete()

      val state = model.state.first { it.settleFirst != null }
      assertEquals(Cents(10_000), state.settleFirst)
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  @Test
  fun deletingASettledContactWithoutUndoQueuesOneArchive() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      fixture.seedCommands(listOf(person))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      model.state.first { it.loaded }

      model.requestDelete()
      model.state.first { it.confirmDelete }
      model.confirmDelete()
      val undo = model.state.first { it.undoName != null }
      assertEquals("سامي", undo.undoName)
      assertTrue(outboxRows(fixture).isEmpty())

      model.commitDelete()
      model.commitDelete()

      val done = model.state.first { it.done || it.error != null }
      assertTrue("delete failed: ${done.error}", done.done)
      val rows = outboxRows(fixture)
      assertEquals(1, rows.size)
      assertEquals(CommandType.CONTACT_ARCHIVE, rows.single().type)
      assertEquals(OutboxState.QUEUED, rows.single().state)
    }
  }

  @Test
  fun theConfirmedDeleteStillQueuesWhenTheScreenIsGone() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      fixture.seedCommands(listOf(person))
      val model =
          ContactDetailViewModel(
              fixture.graph.contactDetailSource(),
              person.entityId,
              context,
              undoWindowMs = 50,
          )
      model.state.first { it.loaded }
      model.requestDelete()
      model.state.first { it.confirmDelete }
      model.confirmDelete()
      model.state.first { it.undoName != null }

      // The user leaves the Contact: the screen and the ViewModel scope are gone, and the undo
      // window must still end in the archive the confirm dialog promised.
      model.viewModelScope.cancel()
      Thread.sleep(500)

      val rows = outboxRows(fixture)
      assertEquals(1, rows.size)
      assertEquals(CommandType.CONTACT_ARCHIVE, rows.single().type)
    }
  }

  @Test
  fun undoingTheDeleteQueuesNothing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      fixture.seedCommands(listOf(person))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      model.state.first { it.loaded }

      model.requestDelete()
      model.state.first { it.confirmDelete }
      model.confirmDelete()
      model.state.first { it.undoName != null }
      // A move to the Play app waits for this window (#486).
      val windows = checkNotNull(fixture.graph.current.value).repository.undoWindows
      assertEquals(1, windows.value)

      model.undoDelete()

      assertEquals(0, windows.value)
      val state = model.state.first { it.undoName == null }
      assertNull(state.undoName)
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  @Test
  fun anOfflineArchiveShowsTheRefusalAndQueuesNothing() = runTest {
    var online = true
    TestGraph.signedIn(online = { online }).use { fixture ->
      val person = contact("سامي", contactId(1))
      fixture.seedCommands(listOf(person))
      // The refusal is produced by a job this test starts, so the test holds the scope and joins
      // that job instead of waiting for the state it happens to write. Waiting on the state alone
      // left the job running past the assertion, and under CI load that raced the fixture closing
      // the database underneath it (#168).
      val undoScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
      try {
        val model =
            ContactDetailViewModel(
                    fixture.graph.contactDetailSource(),
                    person.entityId,
                    context,
                    undoScope = undoScope,
                )
                .also { fixture.closeWithStore(it.viewModelScope) }
        model.state.first { it.loaded }
        model.requestDelete()
        model.state.first { it.confirmDelete }
        model.confirmDelete()
        model.state.first { it.undoName != null }
        online = false

        model.commitDelete()
        undoScope.coroutineContext.job.children.toList().joinAll()

        val state = model.state.first { it.error != null }
        assertEquals(context.getString(R.string.contacts_delete_offline), state.error)
        assertFalse(state.done)
        assertTrue(outboxRows(fixture).isEmpty())
        assertTrue(
            checkNotNull(fixture.graph.current.value).personLedger.wholeView().contacts.any {
              it.id == person.entityId
            }
        )
      } finally {
        undoScope.cancel()
      }
    }
  }

  @Test
  fun aPayableBalanceAlsoPreventsArchiving() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1))
      fixture.seedCommands(
          listOf(person, debt(person.entityId, 1000, direction = Direction.PAYABLE))
      )
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      model.state.first { it.loaded && it.payable == Cents(1000) }
      model.requestDelete()
      val state = model.state.first { it.settleFirst != null }
      assertEquals(Cents(1000), state.settleFirst)
      assertFalse(state.confirmDelete)
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  @Test
  fun anOverpaymentIsOnePaymentRowCarryingWhatSettledAndWhatBecameCredit() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val owed = debt(person.entityId, amount = 25_000, minute = 1)
      // One save: the payment that settles the Debt, and the credit Debt for the excess, at the
      // same instant — that is how the quick-add flow writes a compound.
      val paid = payment(owed.entityId, amount = 25_000, minute = 2)
      val credit = creditDebt(person.entityId, amount = 25_000, minute = 2)
      fixture.seedCommands(listOf(person, owed, paid, credit))

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded && it.movements.isNotEmpty() }

      assertEquals("the credit Debt is not a row of its own", 2, state.movements.size)
      val row = state.movements.first { it.kind == MovementKind.PAYMENT }
      assertEquals("the row states the payment the owner typed", Cents(50_000), row.amount)
      assertEquals("half of it settled the Debt", Cents(25_000), row.settled)
      assertEquals("the rest is credit", Cents(25_000), row.credit)
      assertTrue("nothing used the credit yet", row.canDelete)
    }
  }

  @Test
  fun aPaymentOnAZeroBalanceIsAPaymentRowNotAPayableDebt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      // Nothing owed: the quick-add flow writes only the credit Debt, with no payment parts.
      val credit = creditDebt(person.entityId, amount = 30_000, minute = 1)
      val later = debt(person.entityId, amount = 20_000, minute = 2)
      fixture.seedCommands(
          listOf(person, credit, later, offset(later.entityId, credit.entityId, 20_000, minute = 2))
      )

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded && it.movements.size == 2 }

      val row = state.movements.first { it.id == credit.entityId }
      assertEquals(MovementKind.PAYMENT, row.kind)
      assertEquals(Direction.RECEIVABLE, row.direction)
      assertEquals(Cents(30_000), row.amount)
      assertEquals(null, row.offsetted)
      assertEquals(Cents.ZERO, row.settled)
      assertEquals(Cents(30_000), row.credit)
      assertFalse("a later Debt used the credit", row.canDelete)
      assertEquals(context.getString(R.string.contacts_delete_credit_used), row.blockedReason)
    }
  }

  @Test
  fun aDebtPaidFromCreditSaysHowMuchWasDeducted() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val credit = creditDebt(person.entityId, amount = 25_000, minute = 1)
      val later = debt(person.entityId, amount = 10_000, minute = 2)
      fixture.seedCommands(
          listOf(person, credit, later, offset(later.entityId, credit.entityId, 10_000, minute = 2))
      )

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded && it.movements.isNotEmpty() }

      val row = state.movements.first { it.id == later.entityId }
      assertEquals(Cents(10_000), row.offsetted)
    }
  }

  @Test
  fun reversingAnOverpayingPaymentQueuesTheReversalAndTheZeroCorrection() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val owed = debt(person.entityId, amount = 15_000, minute = 1)
      val more = debt(person.entityId, amount = 10_000, minute = 1)
      val paid = payment(owed.entityId, amount = 15_000, minute = 2)
      val paidMore = payment(more.entityId, amount = 10_000, minute = 2)
      val credit = creditDebt(person.entityId, amount = 25_000, minute = 2)
      fixture.seedCommands(listOf(person, owed, more, paid, paidMore, credit))

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state =
          model.state.first { it.loaded && it.movements.any { it.kind == MovementKind.PAYMENT } }

      model.deleteConfirmed(state.movements.first { it.kind == MovementKind.PAYMENT }.id)

      val rows = awaitOutbox(fixture, 3)
      assertEquals(
          "a credit spent elsewhere must refuse the reversals too",
          listOf(
              CommandType.DEBT_CORRECT,
              CommandType.PAYMENT_REVERSE,
              CommandType.PAYMENT_REVERSE,
          ),
          rows.map { it.type },
      )
      assertEquals(
          setOf(paid.entityId, paidMore.entityId),
          rows.drop(1).map { (it.command.payload() as PaymentReverse).paymentId }.toSet(),
      )
      val first = listOf(rows[0].operationId)
      assertEquals(listOf(emptyList(), first, first), rows.map { it.command.dependsOn })
      val correction = rows[0].command.payload() as DebtCorrect
      assertEquals(credit.entityId, correction.debtId)
      assertEquals(Cents.ZERO, correction.amountCents)
    }
  }

  @Test
  fun reversingIsRefusedOncePartOfTheCreditWasUsed() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val owed = debt(person.entityId, amount = 25_000, minute = 1)
      val paid = payment(owed.entityId, amount = 25_000, minute = 2)
      val credit = creditDebt(person.entityId, amount = 25_000, minute = 2)
      val later = debt(person.entityId, amount = 10_000, minute = 3)
      fixture.seedCommands(
          listOf(
              person,
              owed,
              paid,
              credit,
              later,
              offset(later.entityId, credit.entityId, 10_000, minute = 3),
          )
      )

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state =
          model.state.first { it.loaded && it.movements.any { it.kind == MovementKind.PAYMENT } }
      val row = state.movements.first { it.kind == MovementKind.PAYMENT }

      assertFalse("part of the credit is spent", row.canDelete)
      assertEquals(
          context.getString(R.string.contacts_delete_credit_used),
          row.blockedReason,
      )

      model.deleteConfirmed(row.id)
      Thread.sleep(300)
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  @Test
  fun aCreditCorrectedToZeroLeavesTheHistory() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val credit = creditDebt(person.entityId, amount = 25_000, minute = 1)
      val zeroed =
          Commands.debtCorrect(
              Events.origin,
              Events.at(2),
              credit.entityId,
              expectedVersion = 1,
              amount = Cents.ZERO,
              reason = "الدفعة عُكست",
              entityId = UUID.randomUUID().toString(),
              operationId = UUID.randomUUID().toString(),
          )
      fixture.seedCommands(listOf(person, credit, zeroed))

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val state = model.state.first { it.loaded }

      assertTrue("a zeroed credit is deleted", state.movements.isEmpty())
    }
  }

  @Test
  fun aDebtIsDeletedOnlyWhenItsUndoWindowEnds() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val open = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      fixture.seedCommands(listOf(person, open))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      val row = model.state.first { it.movements.isNotEmpty() }.movements.single()
      assertTrue(row.canDelete)

      model.askDeleteMovement(row.id)
      model.state.first { it.deleting != null }
      model.confirmDeleteMovement()
      assertEquals(MovementKind.DEBT, model.state.first { it.undoMovement != null }.undoMovement)
      assertTrue("nothing is queued inside the undo window", outboxRows(fixture).isEmpty())
      val windows = checkNotNull(fixture.graph.current.value).repository.undoWindows
      assertEquals(1, windows.value)

      model.commitMovementDelete()
      val correction = awaitOutbox(fixture, 1).single().command.payload() as DebtCorrect
      windows.first { it == 0 }
      assertEquals(open.entityId, correction.debtId)
      assertEquals(Cents.ZERO, correction.amountCents)
      val waiting = model.state.first { it.movements.singleOrNull()?.deletePending == true }
      assertEquals(Cents(10_000), waiting.balance)
      assertFalse(waiting.movements.single().canDelete)
      fixture.settleAll()
      val after = model.state.first { it.movements.isEmpty() && it.balance == Cents.ZERO }
      assertNull(after.deleting)
    }
  }

  @Test
  fun deletingAThirtyShekelPaymentRestoresItToTheBalanceAfterSync() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val original = debt(person.entityId, 13_000, id = contactId(11), minute = 1)
      val paid = payment(original.entityId, 3_000, id = contactId(12), minute = 2)
      fixture.seedCommands(listOf(person, original, paid))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      val before = model.state.first { it.movements.size == 2 }
      val row = before.movements.first { it.id == paid.entityId }
      assertEquals(Cents(10_000), before.balance)
      assertEquals(13_000L, before.netAfterDeleting(row))
      model.deleteConfirmed(row.id)
      awaitOutbox(fixture, 1)
      fixture.settleAll()
      val after = model.state.first { it.balance == Cents(13_000) && it.movements.size == 1 }
      assertEquals(listOf(original.entityId), after.movements.map { it.id })
    }
  }

  @Test
  fun cancellingTheDeleteDialogsQueuesNothing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val open = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      fixture.seedCommands(listOf(person, open))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      val row = model.state.first { it.movements.isNotEmpty() }.movements.single()

      model.askDeleteMovement(row.id)
      model.dismissDeleteMovement()
      model.confirmDeleteMovement()
      model.askDeleteMovement(row.id)
      model.confirmDeleteMovement()
      model.undoMovementDelete()
      model.commitMovementDelete()

      // State is combined on its own coroutine, so wait for it to settle, not for the first
      // emission without an undo: that can still be the one from the second ask.
      model.state.first { it.undoMovement == null && it.deleting == null }
      assertTrue(outboxRows(fixture).isEmpty())
    }
  }

  @Test
  fun aDebtWithAPaymentCannotBeDeletedUntilThePaymentIsGone() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سمير", contactId(1), minute = 0)
      val open = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      val paid = payment(open.entityId, 4_000, id = contactId(12), minute = 2)
      fixture.seedCommands(listOf(person, open, paid))
      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also { fixture.closeWithStore(it.viewModelScope) }
      val rows = model.state.first { it.movements.size == 2 }.movements

      val row = rows.first { it.id == open.entityId }
      assertFalse(row.canDelete)
      assertEquals(context.getString(R.string.contacts_delete_debt_paid), row.blockedReason)
      assertTrue(rows.first { it.id == paid.entityId }.canDelete)

      // The reason is said when the delete is tried, and no confirm opens.
      model.askDeleteMovement(row.id)
      val refused = model.state.first { it.error != null }
      assertEquals(context.getString(R.string.contacts_delete_debt_paid), refused.error)
      assertEquals(null, refused.deleting)
    }
  }

  @Test
  fun thePageStateIsTheSameForEveryPersonAndAnotherPersonsQueuedPaymentStaysOnTheirPage() =
      runTest {
        TestGraph.signedIn().use { fixture ->
          val store = checkNotNull(fixture.graph.current.value)
          val a = contactId(1)
          val b = contactId(2)
          val debtA = debt(a, 10_000, id = contactId(11), minute = 2)
          val debtB = debt(b, 4_000, id = contactId(12), minute = 3)
          val paidB = payment(debtB.entityId, 1_000, id = contactId(13), minute = 4)
          fixture.seedCommands(
              listOf(contact("أ", a, minute = 0), contact("ب", b, minute = 1), debtA, debtB, paidB)
          )
          val queuedPayment = store.seedPayment(debtB.entityId, Cents(2_000))

          val modelA =
              ContactDetailViewModel(fixture.graph.contactDetailSource(), a, context).also {
                fixture.closeWithStore(it.viewModelScope)
              }
          val stateA = modelA.state.first { it.loaded && it.movements.isNotEmpty() }

          // Nothing on A's page changes: their one Debt row, no rows of B.
          assertEquals("أ", stateA.name)
          assertEquals(Cents(10_000), stateA.balance)
          assertEquals(Cents.ZERO, stateA.payable)
          assertEquals(listOf(debtA.entityId), stateA.movements.map { it.id })
          assertFalse(stateA.movements.single().pending)

          val modelB =
              ContactDetailViewModel(fixture.graph.contactDetailSource(), b, context).also {
                fixture.closeWithStore(it.viewModelScope)
              }
          val stateB = modelB.state.first { it.movements.size == 3 && it.balance == Cents(1_000) }

          // B's page still shows their confirmed payment and the queued one.
          assertEquals(
              setOf(debtB.entityId, paidB.entityId, queuedPayment),
              stateB.movements.map { it.id }.toSet(),
          )
          assertTrue(stateB.movements.first { it.id == queuedPayment }.pending)
        }
      }

  @Test
  fun sharingTheStatementIsBuiltFromTheViewThatHoldsOnlyThisPersonsRows() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val a = contactId(1)
      val b = contactId(2)
      val debtA = debt(a, 10_000, id = contactId(11), minute = 2)
      val debtB = debt(b, 4_000, id = contactId(12), minute = 3)
      val paidB = payment(debtB.entityId, 1_000, id = contactId(13), minute = 4)
      fixture.seedCommands(
          listOf(contact("أ", a, minute = 0), contact("ب", b, minute = 1), debtA, debtB, paidB)
      )
      store.seedPayment(debtB.entityId, Cents(2_000))
      val whole = store.personLedger.wholeView()
      assertTrue(whole.payments.any { row -> row.pending })

      var shared: LedgerView? = null
      val model =
          ContactDetailViewModel(
                  fixture.graph.contactDetailSource(),
                  a,
                  context,
                  shareStatement = { _, _, view, _, _, _ -> shared = view },
              )
              .also { fixture.closeWithStore(it.viewModelScope) }
      model.state.first { it.loaded && it.movements.isNotEmpty() }
      model.share(context)

      val statement = checkNotNull(shared)
      assertEquals(
          "the same ContactView for the person the page shows",
          whole.contacts.first { it.id == a },
          statement.contacts.first { it.id == a },
      )
      assertEquals(
          "their debts as today's whole-store view holds them",
          whole.debts.filter { it.contactId == a },
          statement.debts,
      )
      assertEquals(
          "their payments as today's whole-store view holds them",
          whole.payments.filter { it.contactId == a },
          statement.payments,
      )
      assertEquals(whole.net(a), statement.net(a))
      // B's queued payment is on B's page, not in A's statement.
      assertTrue(whole.payments.any { it.contactId == b && it.pending })
      assertFalse(statement.payments.any { it.contactId != a })
    }
  }

  @Test
  fun theTimelineRowsCarryMonthHeadersAndBalancesAfterInBothOrders() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val octDebt = debt(person.entityId, 10_000, id = contactId(11), minute = 0)
      val octPayment = payment(octDebt.entityId, 4_000, id = contactId(12), minute = 1)
      val novPayable =
          debt(
              person.entityId,
              2_000,
              direction = Direction.PAYABLE,
              id = contactId(13),
              minute = 43_200,
          )
      fixture.seedCommands(listOf(person, octDebt, octPayment, novPayable))

      val model =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), person.entityId, context)
              .also {
                fixture.closeWithStore(it.viewModelScope)
              }
      val newest = model.state.first { it.loaded && it.movements.size == 3 }

      val octMonth = YearMonth.from(Events.at(0).atZone(ZoneId.systemDefault()))
      val novMonth = YearMonth.from(Events.at(43_200).atZone(ZoneId.systemDefault()))
      val expected =
          mapOf(
              octDebt.entityId to 10_000L,
              octPayment.entityId to 6_000L,
              novPayable.entityId to 4_000L,
          )

      assertEquals(5, newest.timeline.size)
      assertTrue(newest.timeline[0] is ContactTimelineRow.Month)
      assertEquals(novMonth, (newest.timeline[0] as ContactTimelineRow.Month).month)
      assertTrue(newest.timeline[1] is ContactTimelineRow.Movement)
      assertEquals(
          novPayable.entityId,
          (newest.timeline[1] as ContactTimelineRow.Movement).movement.id,
      )
      assertEquals(4_000L, (newest.timeline[1] as ContactTimelineRow.Movement).balanceAfter)
      assertTrue(newest.timeline[2] is ContactTimelineRow.Month)
      assertEquals(octMonth, (newest.timeline[2] as ContactTimelineRow.Month).month)
      assertTrue(newest.timeline[3] is ContactTimelineRow.Movement)
      assertEquals(
          octPayment.entityId,
          (newest.timeline[3] as ContactTimelineRow.Movement).movement.id,
      )
      assertEquals(6_000L, (newest.timeline[3] as ContactTimelineRow.Movement).balanceAfter)
      assertTrue(newest.timeline[4] is ContactTimelineRow.Movement)
      assertEquals(
          octDebt.entityId,
          (newest.timeline[4] as ContactTimelineRow.Movement).movement.id,
      )
      assertEquals(10_000L, (newest.timeline[4] as ContactTimelineRow.Movement).balanceAfter)
      newest.timeline.filterIsInstance<ContactTimelineRow.Movement>().forEach { row ->
        assertEquals(expected[row.movement.id], row.balanceAfter)
      }
    }
  }

  @Test
  fun theSavedKindDecidesTheSupplierLookNotAPayableMovement() = runTest {
    TestGraph.signedIn().use { fixture ->
      // A customer's «له» credit is a payable debt; they stay a customer.
      val customer = contact("سامي", contactId(1), minute = 0)
      val credit =
          debt(
              customer.entityId,
              3_000,
              direction = Direction.PAYABLE,
              id = contactId(11),
              minute = 1,
          )
      val supplier = contact("مورد", contactId(2), minute = 2, kind = ContactKind.SUPPLIER)
      fixture.seedCommands(listOf(customer, credit, supplier))

      fun model(id: String) =
          ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
            fixture.closeWithStore(it.viewModelScope)
          }
      val asCustomer = model(customer.entityId).state.first { it.loaded && it.movements.size == 1 }
      assertFalse(asCustomer.isSupplier)
      assertTrue(model(supplier.entityId).state.first { it.loaded }.isSupplier)
    }
  }

  @Test
  fun settledDebtsAndTheirPaymentsLeaveTheOpenList() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val first = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      val second = debt(person.entityId, 5_000, id = contactId(12), minute = 2)
      // One Payment over both Debts: 100 settles the first, 20 is part of the second.
      val whole = payment(first.entityId, 10_000, id = contactId(13), minute = 3)
      val part = payment(second.entityId, 2_000, id = contactId(14), minute = 3)
      fixture.seedCommands(listOf(person, first, second, whole, part))
      val model = modelFor(fixture, person.entityId)

      val partly = model.state.first { it.loaded && it.movements.size == 3 }
      assertEquals(listOf(whole.entityId, second.entityId), ids(partly.timeline))
      assertEquals(listOf(first.entityId), ids(partly.settledTimeline))
      assertEquals(1, partly.settledCount)

      // Queued, not synced: the outbox entry settles the rest straight away.
      checkNotNull(fixture.graph.current.value).seedContactPayment(person.entityId, Cents(3_000))
      val paid = model.state.first { it.settledCount == 4 }
      assertTrue(paid.timeline.isEmpty())
      assertEquals(4, ids(paid.settledTimeline).size)
    }
  }

  @Test
  fun aCreditOnlyPaymentStaysOpenUntilItsCreditIsUsed() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      // Nothing owed when it was paid: only the credit Debt is written.
      val credit = creditDebt(person.entityId, amount = 3_000, minute = 1)
      fixture.seedCommands(listOf(person, credit))
      val model = modelFor(fixture, person.entityId)

      val unspent = model.state.first { it.loaded && it.movements.size == 1 }
      assertEquals(0, unspent.settledCount)
      assertEquals(1, ids(unspent.timeline).size)

      val later = debt(person.entityId, amount = 3_000, minute = 2)
      checkNotNull(fixture.graph.current.value)
          .outbox
          .append(listOf(later, offset(later.entityId, credit.entityId, 3_000, minute = 2)))
      val spent = model.state.first { it.movements.size == 2 && it.settledCount == 2 }
      assertTrue(spent.timeline.isEmpty())
    }
  }

  @Test
  fun anOverpaymentWithUnspentCreditStaysOpenBesideItsSettledDebt() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val owed = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      val paid = payment(owed.entityId, 10_000, minute = 2)
      val excess = creditDebt(person.entityId, amount = 5_000, minute = 2)
      fixture.seedCommands(listOf(person, owed, paid, excess))
      val model = modelFor(fixture, person.entityId)

      val state = model.state.first { it.loaded && it.movements.size == 2 }
      assertEquals(listOf(owed.entityId), ids(state.settledTimeline))
      assertEquals(MovementKind.PAYMENT, state.movements.single { !it.isSettled }.kind)
    }
  }

  @Test
  fun aPartlyPaidDebtCarriesWhatIsLeftAndEveryRowItsFullHistoryBalance() = runTest {
    TestGraph.signedIn().use { fixture ->
      val person = contact("سامي", contactId(1), minute = 0)
      val first = debt(person.entityId, 10_000, id = contactId(11), minute = 1)
      val second = debt(person.entityId, 5_000, id = contactId(12), minute = 2)
      val whole = payment(first.entityId, 10_000, id = contactId(13), minute = 3)
      val part = payment(second.entityId, 2_000, id = contactId(14), minute = 3)
      fixture.seedCommands(listOf(person, first, second, whole, part))

      val state = modelFor(fixture, person.entityId).state.first { it.movements.size == 3 }
      val rows =
          (state.timeline + state.settledTimeline)
              .filterIsInstance<ContactTimelineRow.Movement>()
              .associateBy { it.movement.id }
      assertEquals(Cents(3_000), rows.getValue(second.entityId).movement.left)
      assertNull(rows.getValue(first.entityId).movement.left)
      assertNull(rows.getValue(whole.entityId).movement.left)
      // The settled first Debt still counts in the open rows' balances.
      assertEquals(10_000L, rows.getValue(first.entityId).balanceAfter)
      assertEquals(15_000L, rows.getValue(second.entityId).balanceAfter)
      assertEquals(3_000L, rows.getValue(whole.entityId).balanceAfter)
    }
  }

  private fun modelFor(fixture: TestGraph, id: String) =
      ContactDetailViewModel(fixture.graph.contactDetailSource(), id, context).also {
        fixture.closeWithStore(it.viewModelScope)
      }

  private fun ids(rows: List<ContactTimelineRow>) =
      rows.filterIsInstance<ContactTimelineRow.Movement>().map { it.movement.id }

  private fun ContactDetailViewModel.deleteConfirmed(movementId: String) {
    askDeleteMovement(movementId)
    confirmDeleteMovement()
    commitMovementDelete()
  }

  private suspend fun outboxRows(fixture: TestGraph) =
      checkNotNull(fixture.graph.current.value).outbox.snapshot()

  private suspend fun awaitOutbox(fixture: TestGraph, count: Int): List<OutboxRow> {
    val deadline = System.currentTimeMillis() + 5_000
    while (outboxRows(fixture).size < count && System.currentTimeMillis() < deadline) {
      Thread.sleep(10)
    }
    return outboxRows(fixture)
  }
}
