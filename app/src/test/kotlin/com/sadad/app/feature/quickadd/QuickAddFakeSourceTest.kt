package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.R
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.db.Events
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.CommandType
import com.sadad.ledger.ContactCreate
import com.sadad.ledger.ContactKind
import com.sadad.ledger.ContactView
import com.sadad.ledger.DebtCreate
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.DebtView
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.LedgerView
import com.sadad.ledger.PaymentCreate
import java.time.Instant
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/**
 * The ViewModel built from [QuickAddSource] alone: no `AppGraph`, no Room database and no
 * `MockWebServer`. The store-backed tests cover the outbox and the Ledger; these cover what the
 * flow does with what the source gives it.
 */

// Commands refuse an id that is not a UUID, so the fake ledger uses real ones.
private const val C1 = "0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d"
private const val C2 = "1b2c3d4e-5f6a-4b7c-8d8e-9f0a1b2c3d4e"
private const val C3 = "2b3c4d5e-6f7a-4b8c-9d0e-1f2a3b4c5d6e"

@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddFakeSourceTest {
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val viewModels = mutableListOf<QuickAddViewModel>()

  @After
  fun tearDown() {
    runBlocking { stopViewModels() }
    jobs.cancel()
  }

  /** Cancels each view model and waits until its collectors have ended, before Main changes. */
  private suspend fun stopViewModels() {
    viewModels.forEach { vm -> vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
  }

  private class FakeSource(val jobs: CoroutineScope, summaries: List<ContactSummaryEntity>) :
      QuickAddSource {
    val store = HoldingStore(jobs)
    val appended
      get() = store.appended

    override val summaries = MutableStateFlow<List<ContactSummaryEntity>?>(summaries)
    override val summaryReady = MutableStateFlow(true)
    override val permissions = flowOf(emptyMap<String, Boolean>())
    override val blocked = flowOf(false)

    @Volatile var openStore: String? = null

    @Volatile var person: LedgerView? = null

    /** Keeps the read before a save's write from ending until it completes. */
    @Volatile var personGate: CompletableDeferred<Unit>? = null

    override suspend fun personView(contactId: String): LedgerView? {
      personGate?.await()
      return person
    }

    override fun storeId() = openStore

    /** Answers instead of the store's holds: a read that fails, or no open store. */
    @Volatile var check: (() -> Boolean?)? = null

    override suspend fun isRecorded(entryId: String): Boolean? {
      check?.let {
        return it()
      }
      return store.holds.flatten().any { it.entityId == entryId }
    }

    override fun open(): QuickAddStore = store
  }

  /**
   * Records what the flow does with the outbox: [hold] writes, [release] queues ([appended]
   * completes with the released commands, once), [discard] is the undo.
   */
  private class HoldingStore(override val jobs: CoroutineScope) : QuickAddStore {
    val holds = ConcurrentLinkedQueue<List<LedgerCommand>>()
    val releases = ConcurrentLinkedQueue<List<String>>()
    val discards = ConcurrentLinkedQueue<List<String>>()
    val appended = CompletableDeferred<List<LedgerCommand>>()
    @Volatile var holdError: Exception? = null

    /** Keeps a hold from being written until it completes, for the app that dies meanwhile. */
    @Volatile var holdGate: CompletableDeferred<Unit>? = null
    @Volatile var releaseError: Exception? = null

    /** Keeps an undo's delete from landing until it completes. */
    @Volatile var discardGate: CompletableDeferred<Unit>? = null
    @Volatile var discardError: Exception? = null

    override fun origin() = Events.origin

    override fun isOnline() = true

    /** How many holds were asked for, written or not. */
    val asked = AtomicInteger()

    override suspend fun hold(commands: List<LedgerCommand>, entryId: String): Boolean {
      holdError?.let { throw it }
      asked.incrementAndGet()
      holdGate?.await()
      return synchronized(holds) {
        val recorded = holds.flatten().any { it.entityId == entryId }
        if (!recorded) holds += commands
        !recorded
      }
    }

    override suspend fun release(operationIds: List<String>) {
      releaseError?.let { throw it }
      releases += operationIds
      appended.complete(holds.flatten().filter { it.operationId in operationIds })
    }

    override suspend fun discard(operationIds: List<String>) {
      discardGate?.await()
      discardError?.let { throw it }
      discards += operationIds
    }
  }

  /** Types 85 for خالد and saves; the entry waits in [pending] for its window. */
  private suspend fun savedDebt(
      pending: PendingEntries = PendingEntries(100),
      contactId: String? = null,
      source: FakeSource =
          FakeSource(jobs, listOf(summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 1))),
  ): Pair<FakeSource, QuickAddViewModel> {
    val model =
        QuickAddViewModel(source, contactId, false, SavedStateHandle(), pending).also {
          viewModels.add(it)
        }
    model.state.first { it.loaded }
    if (contactId == null) model.pick(C1) else model.state.first { it.selected != null }
    model.press("8")
    model.press("5")
    model.chooseNoNote()
    model.save(context)
    return source to model
  }

  @Test
  fun aSaveGivesABlankPickerOnePendingEntryAndNothingQueued() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, model) = savedDebt(pending)
      val entry = pending.current.first { it != null }!!
      val blank = model.state.first { it.step == QuickAddStep.PICKER }
      assertEquals(null, blank.selected)
      assertEquals("", blank.amount)
      assertEquals(1, source.store.holds.single().size)
      assertEquals("سجّل ₪85 على خالد", entry.sentence)
      Thread.sleep(200)
      assertTrue("nothing reaches the outbox inside the window", source.store.releases.isEmpty())
    }
  }

  @Test
  fun theWindowsEndQueuesTheEntryOnceAndEmptiesTheHolder() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(100)
      val (source, _) = savedDebt(pending)
      val held =
          source.store.holds.let { holds ->
            pending.current.first { it != null }
            holds.single()
          }
      assertEquals(held, source.appended.await())
      pending.current.first { it == null }
      Thread.sleep(200)
      assertEquals(listOf(held.map { it.operationId }), source.store.releases.toList())
      assertTrue(source.store.discards.isEmpty())
    }
  }

  @Test
  fun undoInsideTheWindowQueuesNothingEver() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(300)
      val (source, _) = savedDebt(pending)
      val entry = pending.current.first { it != null }!!
      val ids = source.store.holds.single().map { it.operationId }

      assertTrue(pending.undo(entry))
      assertEquals(null, pending.current.value)
      val deadline = System.currentTimeMillis() + 3_000
      while (source.store.discards.isEmpty() && System.currentTimeMillis() < deadline) delay(10)
      assertEquals(listOf(ids), source.store.discards.toList())
      Thread.sleep(600)
      assertTrue("the window's end must not queue an undone entry", source.store.releases.isEmpty())
      assertFalse("a late second undo does nothing", pending.undo(entry))
      pending.commitAll()
      Thread.sleep(100)
      assertTrue(source.store.releases.isEmpty())
    }
  }

  @Test
  fun aDiscardThatFailsIsLogged() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, _) = savedDebt(pending)
      val entry = pending.current.first { it != null }!!
      source.store.discardError = IllegalStateException("disk full")

      assertTrue(pending.undo(entry))
      assertTrue(pending.settle(C1))

      assertEquals(
          listOf(source.store.discardError),
          ShadowLog.getLogsForTag("PendingEntries").map { it.throwable },
      )
    }
  }

  @Test
  fun aSecondSaveInsideTheWindowQueuesTheFirstOnceAndHoldsTheSecond() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, model) = savedDebt(pending)
      val first = pending.current.first { it != null }!!
      model.state.first { it.step == QuickAddStep.PICKER }
      model.pick(C1)
      model.press("4")
      model.chooseNoNote()
      model.save(context)
      val second = pending.current.first { it != null && it !== first }!!
      assertEquals("سجّل ₪4 على خالد", second.sentence)
      val (a, b) = source.store.holds.toList()
      assertEquals(a, source.appended.await())
      assertFalse("undo of the first is too late now", pending.undo(first))
      Thread.sleep(200)
      assertEquals(listOf(a.map { it.operationId }), source.store.releases.toList())
      assertTrue(b.isNotEmpty())
      assertTrue(source.store.discards.isEmpty())
    }
  }

  @Test
  fun stoppingTheAppQueuesThePendingEntryOnce() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, _) = savedDebt(pending)
      val entry = pending.current.first { it != null }!!
      // ON_STOP and a trim request both land here.
      pending.commitAll()
      pending.commitAll()
      assertEquals(source.store.holds.single(), source.appended.await())
      assertEquals(null, pending.current.value)
      assertFalse(pending.undo(entry))
      Thread.sleep(200)
      assertEquals(1, source.store.releases.size)
    }
  }

  @Test
  fun aSaveFromAContactReturnsToThePickerWithThatPersonFirst() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val source =
          FakeSource(
              jobs,
              listOf(
                  summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 2),
                  summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 1),
              ),
          )
      val (_, model) = savedDebt(pending, contactId = C1, source = source)
      pending.current.first { it != null }
      val picker = model.state.first { it.step == QuickAddStep.PICKER }
      assertEquals(null, picker.selected)
      assertEquals(C1, picker.recentId)
      assertEquals(listOf(C1, C2), picker.people.map { it.id })
    }
  }

  @Test
  fun changingBetweenDebtAndPaymentClearsTheNote() = runBlocking {
    withTimeout(5_000) {
      val model = model(twoPeople())
      model.state.first { it.loaded }
      model.pick(C1)
      model.tapFrequentItem("خبز")

      // A tap on the mode already on changes nothing.
      model.toDebt()
      assertEquals("خبز", model.state.value.note)
      model.toPayment()
      assertEquals("a Debt's note does not follow to a Payment", "", model.state.value.note)

      model.onNoteChange("حوالة")
      model.toPayment()
      assertEquals("حوالة", model.state.value.note)
      model.toDebt()
      assertEquals("", model.state.value.note)

      model.chooseNoNote()
      model.toPayment()
      model.toDebt()
      assertFalse(model.state.value.noNote)
    }
  }

  @Test
  fun anotherPersonStartsWithNoNoteAndNoDueDate() = runBlocking {
    withTimeout(5_000) {
      val saved = SavedStateHandle()
      val model =
          QuickAddViewModel(twoPeople(), null, false, saved, PendingEntries(100)).also {
            viewModels.add(it)
          }
      model.state.first { it.loaded }
      model.pick(C1)
      model.tapFrequentItem("خبز")
      model.onDueDateChange("2026-12-31")

      model.backToPicker()
      model.pick(C1)
      assertEquals("the same person keeps their draft", "خبز", model.state.value.note)

      model.backToPicker()
      model.pick(C2)
      assertEquals("", model.state.value.note)
      assertEquals(null, model.state.value.dueDate)
      assertEquals("", saved.get<String>("quickadd:note"))
      assertEquals(null, saved.get<String>("quickadd:due-date"))

      model.chooseNoNote()
      model.backToPicker()
      model.onQueryChange("منى")
      model.addNewPerson()
      model.confirmNewPerson(context)
      assertFalse("a new person is another person", model.state.value.noNote)
    }
  }

  @Test
  fun aDiscardedEntryAfterASearchShowsEveryoneAgain() = runBlocking {
    withTimeout(5_000) {
      val model = model(twoPeople())
      model.state.first { it.loaded }
      model.onQueryChange("سارة")
      model.state.first { it.people.size == 1 }
      model.pick(C2)
      model.press("5")

      model.requestRestart()
      model.confirmRestart()

      val picker = model.state.first { it.people.size == 2 }
      assertEquals("", picker.query)
      assertEquals(QuickAddStep.PICKER, picker.step)
    }
  }

  /** The picker shows a limited number of people; the one just saved is among them, first. */
  @Test
  fun aSavedPersonFoundBySearchIsFirstInAFullPicker() = runBlocking {
    withTimeout(5_000) {
      fun id(index: Int) = java.util.UUID.nameUUIDFromBytes("p$index".toByteArray()).toString()
      val source =
          FakeSource(
              jobs,
              (1..30).map {
                summary(id(it), "زبون$it", net = 0, openReceivable = 0, atHours = 100 - it)
              },
          )
      val model =
          QuickAddViewModel(source, null, false, SavedStateHandle(), PendingEntries(60_000)).also {
            viewModels.add(it)
          }
      val full = model.state.first { it.loaded }.people.size
      model.onQueryChange("زبون30")
      model.state.first { it.people.size == 1 }
      model.pick(id(30))
      model.press("5")
      model.chooseNoNote()
      model.save(context)

      val picker = model.state.first { it.step == QuickAddStep.PICKER && it.people.size >= full }
      assertEquals(id(30), picker.people.first().id)
      assertEquals(id(1), picker.people[1].id)
    }
  }

  private fun twoPeople() =
      FakeSource(
          jobs,
          listOf(
              summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2),
              summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
          ),
      )

  private fun opened(
      saved: SavedStateHandle,
      contactId: String? = null,
      payment: Boolean = false,
      source: QuickAddSource = twoPeople(),
  ) =
      QuickAddViewModel(source, contactId, payment, saved, PendingEntries(100)).also {
        viewModels.add(it)
      }

  /**
   * What the system gives back after killing the process: the same values in a new handle. The app
   * writes them on Main before the system can ask. The test's unconfined Main runs that write on
   * whichever thread changed the state last, so it is waited for.
   */
  private suspend fun SavedStateHandle.afterDeath(model: QuickAddViewModel): SavedStateHandle {
    while (!holds(model.state.value)) delay(1)
    return SavedStateHandle(keys().associateWith { key -> get<Any?>(key) })
  }

  private fun SavedStateHandle.holds(state: QuickAddState): Boolean {
    val person = state.newPerson?.let { listOf(it.name, it.prefix, it.phone, it.kind.name) }
    return mapOf(
            "step" to state.step.name,
            "payment" to state.payment,
            "from-contact" to state.fromContact,
            "amount" to state.amount,
            "terms" to state.terms.joinToString(","),
            "note" to state.note,
            "no-note" to state.noNote,
            "due-date" to state.dueDate,
            "method" to state.method.name,
            "new-person" to person,
        )
        .all { (key, value) -> get<Any?>("quickadd:$key") == value }
  }

  @Test
  fun aPaymentIsStillAPaymentAfterProcessDeathAndADebtADebt() = runBlocking {
    withTimeout(5_000) {
      val payment = SavedStateHandle()
      val first = opened(payment)
      first.state.first { it.loaded }
      first.pick(C1)
      first.toPayment()
      first.onNoteChange("حوالة")
      first.press("5")
      val again = opened(payment.afterDeath(first)).state.first { it.selected != null }
      assertTrue("a Payment came back as a Debt", again.payment)
      assertEquals("5", again.amount)
      assertEquals("حوالة", again.note)

      val debt = SavedStateHandle()
      val second = opened(debt, contactId = C1, payment = true)
      second.state.first { it.selected != null }
      second.toDebt()
      second.press("7")
      val back =
          opened(debt.afterDeath(second), contactId = C1, payment = true).state.first {
            it.selected != null
          }
      assertFalse("a Debt came back as a Payment", back.payment)
      assertEquals("7", back.amount)
    }
  }

  /** Opened from خالد, then a new entry for سارة: her 30 must never reopen on him. */
  @Test
  fun processDeathBringsBackThePersonOnScreenNotTheOneTheFlowOpenedFor() = runBlocking {
    withTimeout(5_000) {
      val saved = SavedStateHandle()
      val model = opened(saved, contactId = C1)
      model.state.first { it.selected != null }
      model.requestRestart()
      model.pick(C2)
      model.press("3")
      model.press("0")
      model.onNoteChange("خبز")
      model.onDueDateChange("2026-12-31")

      val again =
          opened(saved.afterDeath(model), contactId = C1).state.first { it.selected != null }
      assertEquals(C2, again.selected?.id)
      assertEquals(QuickAddStep.AMOUNT, again.step)
      assertEquals("30", again.amount)
      assertEquals("خبز", again.note)
      assertEquals("2026-12-31", again.dueDate)
      assertFalse("the person can be changed, as before", again.fromContact)
    }
  }

  @Test
  fun processDeathInThePickerComesBackToAPickerWithNoAmount() = runBlocking {
    withTimeout(5_000) {
      val saved = SavedStateHandle()
      val model = opened(saved, contactId = C1)
      model.state.first { it.selected != null }
      model.requestRestart()
      model.pick(C2)
      model.press("3")
      model.backToPicker()

      val again = opened(saved.afterDeath(model), contactId = C1).state.first { it.loaded }
      assertEquals(QuickAddStep.PICKER, again.step)
      assertEquals(null, again.selected)
      assertEquals("", again.amount)
    }
  }

  @Test
  fun aNewPersonsFirstEntrySurvivesProcessDeathWithTheirFields() = runBlocking {
    withTimeout(5_000) {
      val saved = SavedStateHandle()
      val model = opened(saved, contactId = C1)
      model.state.first { it.selected != null }
      model.requestRestart()
      model.onQueryChange("مخبز الأمل")
      model.addNewPerson()
      model.onNewPersonPhone("0599123456")
      model.onNewPersonPrefix("972")
      model.onNewPersonKind(ContactKind.SUPPLIER)
      model.confirmNewPerson(context)
      model.press("4")
      model.chooseNoNote()
      val id = checkNotNull(model.state.value.selected).id

      val source = twoPeople()
      val again = opened(saved.afterDeath(model), contactId = C1, source = source)
      again.state.first { it.loaded }
      assertEquals(id, again.state.value.selected?.id)
      again.save(context)
      val commands = source.appended.await()
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE),
          commands.map { it.type },
      )
      val person = commands[0].payload() as ContactCreate
      assertEquals(id, commands[0].entityId)
      assertEquals("مخبز الأمل", person.name)
      assertEquals("0599123456", person.phone)
      assertEquals("972", person.whatsappCode)
      assertEquals(ContactKind.SUPPLIER, person.kind)
      assertEquals(Cents(400), (commands[1].payload() as DebtCreate).amountCents)
    }
  }

  /** The app dies between the tap and the reset, and the held write lands. */
  private suspend fun assertSavedOnce(source: FakeSource, choose: QuickAddViewModel.() -> Unit) {
    val gate = CompletableDeferred<Unit>()
    source.store.holdGate = gate
    val saved = SavedStateHandle()
    val model = opened(saved, source = source)
    model.state.first { it.loaded }
    model.choose()
    model.press("4")
    model.chooseNoNote()
    model.save(context)
    val left = saved.afterDeath(model)
    gate.complete(Unit)
    model.state.first { it.step == QuickAddStep.PICKER }

    val again = opened(left, source = source)
    val state = again.state.first { it.loaded }
    assertEquals(QuickAddStep.PICKER, state.step)
    assertEquals(null, state.selected)
    assertEquals(null, state.newPerson)
    assertEquals("", state.amount)
    again.save(context)
    delay(200)
    assertEquals("the entry is recorded once", 1, source.store.holds.size)
  }

  @Test
  fun aDebtSavedAsTheAppDiedDoesNotComeBackAsADraft() = runBlocking {
    withTimeout(5_000) { assertSavedOnce(twoPeople()) { pick(C2) } }
  }

  @Test
  fun aPaymentSavedAsTheAppDiedDoesNotComeBackAsADraft() = runBlocking {
    withTimeout(10_000) {
      val nothingOpen = ledger(contact(C1, "خالد"))
      val threeOpen = nothingOpen.copy(debts = listOf(debt(C3, C1, 300, "2026-09-01T00:00:00Z")))
      // The 4 is all credit, then a payment of 3 with 1 of credit.
      for (view in listOf(nothingOpen, threeOpen)) {
        assertSavedOnce(twoPeople().apply { person = view }) {
          pick(C1)
          toPayment()
        }
      }
    }
  }

  @Test
  fun aNewPersonsDebtSavedAsTheAppDiedDoesNotComeBackAsADraft() = runBlocking {
    withTimeout(5_000) {
      assertSavedOnce(twoPeople()) {
        onQueryChange("منى")
        addNewPerson()
        confirmNewPerson(context)
      }
    }
  }

  /** The screen's state was kept while the save still read the ledger, before its write began. */
  @Test
  fun aDebtWhoseSaveWasStillReadingAsTheAppDiedIsNotOfferedAgain() = runBlocking {
    withTimeout(5_000) {
      val gate = CompletableDeferred<Unit>()
      val source = twoPeople().apply { personGate = gate }
      val saved = SavedStateHandle()
      val model = opened(saved, source = source)
      model.state.first { it.loaded }
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)
      val left = saved.afterDeath(model)
      gate.complete(Unit)
      model.state.first { it.step == QuickAddStep.PICKER }

      val state = opened(left, source = source).state.first { it.loaded && !it.unchecked }
      assertEquals(QuickAddStep.PICKER, state.step)
      assertEquals("", state.amount)
      assertEquals(R.string.quickadd_recorded, state.notice)
    }
  }

  @Test
  fun aSaveThatFailsAfterPlusStillSaysSo() = runBlocking {
    withTimeout(5_000) {
      val gate = CompletableDeferred<Unit>()
      val source = twoPeople().apply { store.holdGate = gate }
      val model = opened(SavedStateHandle(), source = source)
      model.state.first { it.loaded }
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)
      while (source.store.asked.get() == 0) delay(1)
      model.requestRestart()
      assertEquals(QuickAddStep.PICKER, model.state.value.step)

      gate.completeExceptionally(IllegalStateException("disk full"))
      val failed = model.state.first { it.error != null }
      assertEquals(context.getString(R.string.quickadd_failed), failed.error)
      assertEquals(QuickAddStep.PICKER, failed.step)
    }
  }

  /** The app died before the write: the draft is all there is, and it saves once. */
  @Test
  fun aSaveThatWasNeverWrittenComesBackAsADraft() = runBlocking {
    withTimeout(5_000) {
      val dying = twoPeople().apply { store.holdGate = CompletableDeferred() }
      val saved = SavedStateHandle()
      val model = opened(saved, source = dying)
      model.state.first { it.loaded }
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)

      val source = twoPeople()
      val again = opened(saved.afterDeath(model), source = source)
      val state = again.state.first { it.selected != null }
      assertEquals(C2, state.selected?.id)
      assertEquals("4", state.amount)
      again.save(context)
      assertEquals(listOf(CommandType.DEBT_CREATE), source.appended.await().map { it.type })
    }
  }

  /** A 4 for سارة, tapped to save, whose write never lands before the process dies. */
  private suspend fun sentDraft(): SavedStateHandle {
    val dying = twoPeople().apply { store.holdGate = CompletableDeferred() }
    val saved = SavedStateHandle()
    val model = opened(saved, source = dying)
    model.state.first { it.loaded }
    model.pick(C2)
    model.press("4")
    model.chooseNoNote()
    model.save(context)
    while (dying.store.asked.get() == 0) delay(1)
    return saved.afterDeath(model)
  }

  /** [sentDraft] restored while the store cannot be read: it stays, and cannot be saved yet. */
  private suspend fun unchecked(source: FakeSource): QuickAddViewModel {
    val again = opened(sentDraft(), source = source)
    val state = again.state.first { it.selected != null }
    assertEquals("4", state.amount)
    assertFalse("it may already be saved", state.canSave)
    return again
  }

  private suspend fun assertCheckedOnTheNextProjection(
      source: FakeSource,
      recordedAfterwards: Boolean,
  ) {
    val again = unchecked(source)
    source.check = { recordedAfterwards }
    source.summaries.value = listOf(summary(C2, "سارة", net = 1, openReceivable = 1, atHours = 3))
    if (recordedAfterwards) {
      val blank = again.state.first { it.step == QuickAddStep.PICKER }
      assertEquals("", blank.amount)
      assertEquals(R.string.quickadd_recorded, blank.notice)
    } else {
      assertEquals("4", again.state.first { it.canSave }.amount)
    }
  }

  @Test
  fun aFailedCheckKeepsTheDraftAndIsTriedAgain() = runBlocking {
    withTimeout(5_000) {
      for (recorded in listOf(false, true)) {
        val source = twoPeople().apply { check = { throw IllegalStateException("unreadable") } }
        assertCheckedOnTheNextProjection(source, recorded)
      }
    }
  }

  @Test
  fun withNoOpenStoreTheCheckWaitsForOne() = runBlocking {
    withTimeout(5_000) {
      for (recorded in listOf(false, true)) {
        assertCheckedOnTheNextProjection(twoPeople().apply { check = { null } }, recorded)
      }
    }
  }

  @Test
  fun aSaveTapWhileUncheckedSaysWhyAndAsksAgain() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople().apply { check = { null } }
      val again = unchecked(source)
      again.save(context)
      assertEquals(R.string.quickadd_unchecked, again.state.value.notice)

      // Nothing in the ledger moves: the tap itself asks again.
      source.check = { false }
      again.save(context)
      assertEquals(null, again.state.first { it.canSave }.notice)
      assertTrue(source.store.holds.isEmpty())
    }
  }

  @Test
  fun whatWasTypedWhileUncheckedIsNotWipedByARecordedAnswer() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople().apply { check = { null } }
      val again = unchecked(source)
      again.press("5")

      source.check = { true }
      again.recheck()

      val state = again.state.first { !it.unchecked }
      assertEquals("45", state.amount)
      assertEquals(R.string.quickadd_recorded_edited, state.notice)
    }
  }

  /** A screen made again while the first hold is still being written. */
  private class Retry(
      val source: FakeSource,
      val gate: CompletableDeferred<Unit>,
      val first: QuickAddViewModel,
      val again: QuickAddViewModel,
  ) {
    suspend fun landFirst() {
      gate.complete(Unit)
      first.state.first { it.step == QuickAddStep.PICKER }
    }
  }

  private suspend fun retry(choose: QuickAddViewModel.() -> Unit = { pick(C2) }): Retry {
    val source = twoPeople()
    val gate = CompletableDeferred<Unit>()
    source.store.holdGate = gate
    val saved = SavedStateHandle()
    val first = opened(saved, source = source)
    first.state.first { it.loaded }
    first.choose()
    first.press("4")
    first.chooseNoNote()
    first.save(context)
    while (source.store.asked.get() == 0) delay(1)
    val again = opened(saved.afterDeath(first), source = source)
    again.state.first { it.canSave }
    return Retry(source, gate, first, again)
  }

  private suspend fun Retry.assertGoneAsRecorded() {
    val blank = again.state.first { it.step == QuickAddStep.PICKER }
    assertEquals("", blank.amount)
    assertEquals(R.string.quickadd_recorded, blank.notice)
    assertEquals("the entry is recorded once", 1, source.store.holds.size)
  }

  @Test
  fun anUneditedRepeatSaysItIsRecordedAndWritesNothing() = runBlocking {
    withTimeout(5_000) {
      with(retry()) {
        landFirst()
        again.save(context)
        assertGoneAsRecorded()
      }
    }
  }

  /** The check before the hold read the store too early: the hold itself refuses. */
  @Test
  fun aRefusedHoldSaysItIsRecorded() = runBlocking {
    withTimeout(5_000) {
      with(retry()) {
        landFirst()
        source.check = { false }
        again.save(context)
        assertGoneAsRecorded()
      }
    }
  }

  @Test
  fun anEditedRepeatStaysAsANewEntry() = runBlocking {
    withTimeout(5_000) {
      with(retry()) {
        again.press("5")
        landFirst()
        again.save(context)

        val kept = again.state.first { it.notice == R.string.quickadd_recorded_edited }
        assertEquals("45", kept.amount)
        assertEquals(QuickAddStep.AMOUNT, kept.step)
        assertEquals(1, source.store.holds.size)

        again.save(context)
        again.state.first { it.step == QuickAddStep.PICKER }
        val (one, two) = source.store.holds.toList()
        assertTrue(one.single().entityId != two.single().entityId)
      }
    }
  }

  /** The first hold paid 60 of 100: the repeat is told it is recorded, not that 60 is over 40. */
  @Test
  fun aRepeatedSupplierPaymentIsCheckedAsRecordedBeforeTheBalance() = runBlocking {
    withTimeout(5_000) {
      val owed = debt(C3, C1, 10_000, "2026-09-01T00:00:00Z").copy(direction = Direction.PAYABLE)
      fun view(remaining: Long) =
          ledger(contact(C1, "مخبز الأمل").copy(kind = ContactKind.SUPPLIER))
              .copy(debts = listOf(owed.copy(remaining = Cents(remaining))))
      val source =
          FakeSource(
              jobs,
              listOf(
                  summary(C1, "مخبز الأمل", net = -10_000, openReceivable = 0, atHours = 1)
                      .copy(kind = ContactKind.SUPPLIER, openPayable = 10_000)
              ),
          )
      source.person = view(10_000)
      val gate = CompletableDeferred<Unit>()
      source.store.holdGate = gate
      val saved = SavedStateHandle()
      val first = opened(saved, payment = true, source = source)
      first.state.first { it.loaded }
      first.pick(C1)
      first.toPayment()
      first.press("6")
      first.press("0")
      first.save(context)
      while (source.store.asked.get() == 0) delay(1)
      val again = opened(saved.afterDeath(first), payment = true, source = source)
      again.state.first { it.canSave }
      gate.complete(Unit)
      first.state.first { it.step == QuickAddStep.PICKER }

      source.person = view(4_000)
      // The balance drops under the repeat's 60: the button is off, so the new row itself asks.
      source.summaries.value =
          listOf(
              summary(C1, "مخبز الأمل", net = -4_000, openReceivable = 0, atHours = 2)
                  .copy(kind = ContactKind.SUPPLIER, openPayable = 4_000)
          )

      val blank = again.state.first { it.step == QuickAddStep.PICKER }
      assertEquals(R.string.quickadd_recorded, blank.notice)
      assertEquals(1, source.store.holds.size)
    }
  }

  @Test
  fun aNewPersonsChangedNameMakesARepeatAnEditedOne() = runBlocking {
    withTimeout(5_000) {
      with(
          retry {
            onQueryChange("منى")
            addNewPerson()
            confirmNewPerson(context)
          }
      ) {
        again.backToPicker()
        again.onNewPersonName("منى علي")
        again.confirmNewPerson(context)
        again.press("4")
        landFirst()
        again.save(context)

        val kept = again.state.first { it.notice == R.string.quickadd_recorded_edited }
        assertEquals("4", kept.amount)
        assertEquals(1, source.store.holds.size)
      }
    }
  }

  @Test
  fun aWriteCancelledByAClosingStoreLeavesTheEntryTyped() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople().apply { store.holdError = CancellationException("closed") }
      val model = opened(SavedStateHandle(), source = source)
      model.state.first { it.loaded }
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)

      assertTrue(model.state.first { !it.saving }.typed)
    }
  }

  @Test
  fun anOldFailureDoesNotHideALaterNotice() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople().apply { store.holdError = IllegalStateException("disk full") }
      val model = opened(SavedStateHandle(), source = source)
      model.state.first { it.loaded }
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)
      model.state.first { it.error != null }

      source.check = { null }
      model.save(context)
      val state = model.state.first { it.notice == R.string.quickadd_unchecked }
      assertEquals(null, state.error)
    }
  }

  @Test
  fun anEmptyNewPersonFormAndASaveInFlightAreNotTyped() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople()
      val model = opened(SavedStateHandle(), source = source)
      model.state.first { it.loaded }
      model.addNewPerson()
      assertFalse(model.state.value.typed)
      model.requestRestart()
      assertFalse("nothing to ask about", model.state.value.restartAsk)

      model.addNewPerson()
      model.onNewPersonPhone("0599123456")
      assertTrue(model.state.value.typed)
      model.requestRestart()
      assertTrue(model.state.value.restartAsk)
      model.confirmRestart()

      source.store.holdGate = CompletableDeferred()
      model.pick(C2)
      model.press("4")
      model.chooseNoNote()
      model.save(context)
      while (source.store.asked.get() == 0) delay(1)
      assertFalse(model.state.value.typed)
    }
  }

  /** The entity and operation ids [choose] and a save write, by one process and by the next. */
  private suspend fun savedTwice(
      view: LedgerView,
      amount: String,
      choose: QuickAddViewModel.() -> Unit,
  ): List<List<LedgerCommand>> {
    val dying = twoPeople().apply { person = view }
    val gate = CompletableDeferred<Unit>()
    dying.store.holdGate = gate
    val saved = SavedStateHandle()
    val model = opened(saved, source = dying)
    model.state.first { it.loaded }
    model.choose()
    amount.forEach { model.press(it.toString()) }
    model.chooseNoNote()
    val left = saved.afterDeath(model)
    val source = twoPeople().apply { person = view }
    val again = opened(left, source = source)
    again.state.first { it.canSave }
    model.save(context)
    again.save(context)
    gate.complete(Unit)
    return listOf(dying, source).map { each ->
      while (each.store.holds.isEmpty()) delay(1)
      each.store.holds.single()
    }
  }

  /** The server rejects a seen entity id row by row, but a seen operation id stops the batch. */
  private fun assertSameEntitiesNewOperations(both: List<List<LedgerCommand>>, size: Int) {
    val (one, two) = both
    assertEquals(size, one.size)
    assertEquals(one.map { it.entityId }, two.map { it.entityId })
    assertTrue(one.map { it.operationId }.none { id -> two.any { it.operationId == id } })
  }

  @Test
  fun aRepeatedBatchRepeatsEntityIdsAndNoOperationId() = runBlocking {
    withTimeout(10_000) {
      val owed = debt(C3, C1, 300, "2026-09-01T00:00:00Z")
      val owing = ledger(contact(C1, "خالد"))
      // Two payment parts and the credit.
      val twoDebts = owing.copy(debts = listOf(owed, debt(C2, C1, 200, "2026-09-02T00:00:00Z")))
      assertSameEntitiesNewOperations(
          savedTwice(twoDebts, "9") {
            pick(C1)
            toPayment()
          },
          3,
      )

      // A debt settled from the credit the person holds.
      val overpaid = owed.copy(direction = Direction.PAYABLE, origin = DebtOrigin.OVERPAYMENT)
      assertSameEntitiesNewOperations(
          savedTwice(owing.copy(debts = listOf(overpaid)), "9") { pick(C1) },
          2,
      )

      // The new person's own id is made with them, so only the debt's repeats across these two.
      val (one, two) =
          savedTwice(owing, "9") {
            onQueryChange("منى")
            addNewPerson()
            confirmNewPerson(context)
          }
      assertEquals(one[1].entityId, two[1].entityId)
    }
  }

  @Test
  fun anEntryTypedInOneStoreIsNotCarriedIntoTheNext() = runBlocking {
    withTimeout(5_000) {
      val source = twoPeople().apply { openStore = "a" }
      val model = opened(SavedStateHandle(), source = source)
      model.state.first { it.loaded }
      model.onQueryChange("منى")
      model.addNewPerson()
      model.confirmNewPerson(context)
      model.press("4")

      source.openStore = "b"
      source.summaries.value = listOf(summary(C3, "سامي", net = 0, openReceivable = 0, atHours = 1))
      val blank = model.state.first { it.step == QuickAddStep.PICKER }
      assertEquals(null, blank.newPerson)
      assertEquals(null, blank.selected)
      assertEquals("", blank.amount)
    }
  }

  /**
   * A supplier is owed 100 and a first payment of 60 is held. The second 60 is tapped while the
   * screen still shows 100: the save reads the person again, finds 40, and refuses.
   */
  @Test
  fun aSupplierPaymentIsCheckedAgainAfterTheHeldFirstOne() = runBlocking {
    withTimeout(5_000) {
      val debt = debt(C3, C1, 10_000, "2026-09-01T00:00:00Z").copy(direction = Direction.PAYABLE)
      fun view(remaining: Long) =
          ledger(contact(C1, "مخبز الأمل").copy(kind = ContactKind.SUPPLIER))
              .copy(debts = listOf(debt.copy(remaining = Cents(remaining))))
      val source =
          SummarySource(
              jobs,
              listOf(
                  summary(C1, "مخبز الأمل", net = -10_000, openReceivable = 0, atHours = 1)
                      .copy(kind = ContactKind.SUPPLIER, openPayable = 10_000)
              ),
              view = { store -> if (store.releases.isEmpty()) view(10_000) else view(4_000) },
          )
      val pending = PendingEntries(60_000)
      val model =
          QuickAddViewModel(source, null, true, SavedStateHandle(), pending).also {
            viewModels.add(it)
          }
      suspend fun paySixty() {
        model.pick(C1)
        model.toPayment()
        model.press("6")
        model.press("0")
        model.save(context)
      }
      model.state.first { it.loaded }
      paySixty()
      pending.current.first { it != null }
      model.state.first { it.step == QuickAddStep.PICKER }

      paySixty()
      val refused = model.state.first { it.overBalance == Cents(4_000) }
      assertEquals(QuickAddStep.AMOUNT, refused.step)
      assertEquals("60", refused.amount)
      assertFalse(refused.canSave)
      assertEquals("المبلغ أكبر من الرصيد المفتوح ₪40", model.preview(context))
      assertEquals("only the first payment is written", 1, source.store.holds.size)
    }
  }

  /** Ticket 252: the summary counts the held payment before the form resets; it must not twice. */
  @Test
  fun theBalanceOnScreenDoesNotMoveWhileASaveIsInFlight() = runBlocking {
    withTimeout(5_000) {
      val debt = debt(C3, C1, 10_000, "2026-09-01T00:00:00Z").copy(direction = Direction.PAYABLE)
      val supplier =
          summary(C1, "مخبز الأمل", net = -10_000, openReceivable = 0, atHours = 1)
              .copy(kind = ContactKind.SUPPLIER, openPayable = 10_000)
      val source =
          SummarySource(
              jobs,
              listOf(supplier),
              person =
                  ledger(contact(C1, "مخبز الأمل").copy(kind = ContactKind.SUPPLIER))
                      .copy(debts = listOf(debt)),
          )
      val gate = CompletableDeferred<Unit>()
      source.store.holdGate = gate
      val model =
          QuickAddViewModel(source, null, true, SavedStateHandle(), PendingEntries(60_000)).also {
            viewModels.add(it)
          }
      model.state.first { it.loaded }
      model.pick(C1)
      model.toPayment()
      model.press("6")
      model.press("0")
      model.save(context)
      model.state.first { it.saving }
      val preview = model.preview(context)

      source.summaries.value =
          listOf(supplier.copy(name = "مخبز النور", net = -4_000, openPayable = 4_000))
      // The rows follow the store; the entry on screen does not.
      val during = model.state.first { it.people.any { person -> person.name == "مخبز النور" } }

      assertEquals(Cents(10_000), during.overBalance)
      assertEquals("مخبز الأمل", during.selected?.name)
      assertEquals(preview, model.preview(context))
      gate.complete(Unit)
      model.state.first { it.step == QuickAddStep.PICKER }
      Unit
    }
  }

  /** Ticket 252: the ledger shows held rows, so a new save must not read them mid-undo. */
  @Test
  fun settleWaitsForTheUndoneRowsToBeDeleted() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, _) = savedDebt(pending)
      val entry = pending.current.first { it != null }!!
      val gate = CompletableDeferred<Unit>()
      source.store.discardGate = gate
      assertTrue(pending.undo(entry))

      val settled = jobs.async { pending.settle(C1) }
      delay(200)
      assertFalse("the rows are still there", settled.isCompleted)

      gate.complete(Unit)
      assertTrue(settled.await())
      assertEquals(1, source.store.discards.size)
    }
  }

  /**
   * The first entry's rows stay held and the second stays on screen, so one more tap saves both.
   */
  @Test
  fun aFailedReleaseDropsNeitherEntry() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val (source, model) = savedDebt(pending)
      val first = pending.current.first { it != null }
      model.state.first { it.step == QuickAddStep.PICKER }
      source.store.releaseError = IllegalStateException("disk full")
      model.pick(C1)
      model.press("4")
      model.chooseNoNote()
      model.save(context)

      model.state.first { it.error != null }
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertEquals("4", model.state.value.amount)
      assertEquals("the second is not written yet", 1, source.store.holds.size)
      assertTrue(source.store.discards.isEmpty())

      source.store.releaseError = null
      model.save(context)
      pending.current.first { it != null && it !== first }
      val (a, b) = source.store.holds.toList()
      assertEquals(a, source.appended.await())
      assertTrue(b.isNotEmpty())
    }
  }

  @Test
  fun aFailedHoldStaysOnTheAmountWithTheFailedTextAndStartsNoWindow() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(jobs, listOf(summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 1)))
      source.store.holdError = IllegalStateException("disk full")
      val model = model(source)
      model.state.first { it.loaded }
      model.pick(C1)
      model.press("8")
      model.press("5")

      model.chooseNoNote()
      model.save(context)
      val failed = model.state.first { it.error != null }
      assertEquals(context.getString(com.sadad.app.R.string.quickadd_failed), failed.error)
      Thread.sleep(300)
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertTrue(source.store.releases.isEmpty())
    }
  }

  private fun model(source: QuickAddSource, contactId: String? = null) =
      QuickAddViewModel(source, contactId, false, SavedStateHandle(), PendingEntries(100)).also {
        viewModels.add(it)
      }

  @Test
  fun thePickerListsTheSourcesPeopleAndTheRouteContactStartsAtTheAmount() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(
              jobs,
              listOf(
                  summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2),
                  summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
              ),
          )

      val picker = model(source).state.first { it.loaded }
      assertEquals(listOf("خالد", "سارة"), picker.people.map { it.name })

      val started = model(source, contactId = C2).state.first { it.selected != null }
      assertEquals(C2, started.selected?.id)
      assertEquals(QuickAddStep.AMOUNT, started.step)
    }
  }

  @Test
  fun aDebtReachesTheStoreOnlyAfterTheUndoWindow() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(jobs, listOf(summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 1)))
      val model = model(source)
      model.state.first { it.loaded }

      model.pick(C1)
      model.press("8")
      model.press("5")
      assertFalse("nothing is appended while the amount is on screen", source.appended.isCompleted)

      model.chooseNoNote()
      model.save(context)
      val command = source.appended.await().single()

      assertEquals(CommandType.DEBT_CREATE, command.type)
      val payload = command.payload() as DebtCreate
      assertEquals(Direction.RECEIVABLE, payload.direction)
      assertEquals(Cents(8_500), payload.amountCents)
      assertEquals(C1, payload.contactId)
    }
  }

  @Test
  fun thePlusKeyAddsAmountsUpAndDeleteReopensTheLastOne() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(jobs, listOf(summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 1)))
      val model = model(source)
      model.state.first { it.loaded }
      model.pick(C1)

      model.press("+") // nothing typed: adds nothing
      model.press("1")
      model.press("2")
      model.press("+")
      model.press("3")
      model.press("0")
      model.press(".")
      model.press("5")
      assertEquals(listOf("12"), model.state.value.terms)
      assertEquals(Cents(4_250), model.state.value.total)

      model.press("+")
      model.delete() // nothing typed: reopens 30.5
      assertEquals(listOf("12"), model.state.value.terms)
      assertEquals("30.5", model.state.value.amount)

      model.chooseNoNote()
      model.save(context)
      val payload = source.appended.await().single().payload() as DebtCreate
      assertEquals(Cents(4_250), payload.amountCents)
      // The parts travel in the note, so the owner can read how the amount added up.
      assertEquals("12+30.5", payload.note)
    }
  }

  @Test
  fun thePickerReadsTheSummariesWithTheStoredOpenBalanceAndNeverCollectsTheWholeView() =
      runBlocking {
        withTimeout(5_000) {
          val source =
              SummarySource(
                  jobs,
                  listOf(
                      summary(C1, "خالد", net = 15_000, openReceivable = 15_000, atHours = 2),
                      summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
                  ),
              )

          val model = model(source)
          val state = model.state.first { it.loaded }

          assertEquals(listOf("خالد", "سارة"), state.people.map { it.name })
          assertEquals(Cents(15_000), state.people.first().net)

          model.pick(C1)
          model.toPayment()
          model.state.first { it.overBalance == Cents(15_000) }

          assertEquals(Cents(15_000), model.state.value.overBalance)
        }
      }

  @Test
  fun aPaymentAllocatesOverThePersonsOwnViewOldestFirst() = runBlocking {
    withTimeout(5_000) {
      val older =
          debt(
              id = "0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d",
              contactId = C1,
              amount = 10_000,
              at = "2026-09-01T00:00:00Z",
          )
      val newer =
          debt(
              id = "1b2c3d4e-5f6a-4b7c-8d8e-9f0a1b2c3d4e",
              contactId = C1,
              amount = 5_000,
              at = "2026-09-02T00:00:00Z",
          )
      val person =
          LedgerView(
              contacts = listOf(contact(C1, "خالد")),
              archivedContacts = emptyList(),
              debts = listOf(older, newer),
              payments = emptyList(),
              receivable = Cents(15_000),
              payable = Cents.ZERO,
              confirmedReceivable = Cents(15_000),
              confirmedPayable = Cents.ZERO,
              pendingContacts = 0,
              pendingDebts = 0,
              pendingPayments = 0,
              excludedOperations = emptySet(),
          )
      val source =
          SummarySource(
              jobs,
              listOf(summary(C1, "خالد", net = 15_000, openReceivable = 15_000, atHours = 2)),
              person = person,
          )

      val model = model(source)
      model.state.first { it.loaded }
      model.pick(C1)
      model.toPayment()
      model.press("1")
      model.press("2")
      model.press("0")
      model.save(context)

      val commands = source.appended.await()
      assertEquals(2, commands.size)
      val parts = commands.map { it.payload() as PaymentCreate }
      assertEquals(listOf(older.id, newer.id), parts.map { it.debtId })
      assertEquals(listOf(Cents(10_000), Cents(2_000)), parts.map { it.amountCents })
    }
  }

  @Test
  fun aSaveTappedBeforeThePersonsViewLandsWaitsWithoutBlockingAndThenSaves() = runBlocking {
    withTimeout(5_000) {
      val gate = CompletableDeferred<Unit>()
      val source =
          SummarySource(
              jobs,
              listOf(summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2)),
              person = ledger(contact(C1, "خالد")),
              personGate = gate,
          )
      val model = model(source)
      model.state.first { it.loaded }
      model.pick(C1)
      model.press("8")
      model.press("5")

      model.chooseNoNote()
      model.save(context)
      assertEquals(
          "the save returns at once and waits for the view",
          QuickAddStep.AMOUNT,
          model.state.value.step,
      )
      assertFalse(source.appended.isCompleted)

      gate.complete(Unit)
      val payload = source.appended.await().single().payload() as DebtCreate
      assertEquals(Cents(8_500), payload.amountCents)
      assertEquals(C1, payload.contactId)
    }
  }

  @Test
  @OptIn(ExperimentalCoroutinesApi::class)
  fun aNewSummaryEmissionUpdatesThePickerRowsForTheTypedQueryOffTheMainThread() = runBlocking {
    withTimeout(5_000) {
      val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "TestMain") }
      val testMain = executor.asCoroutineDispatcher()
      Dispatchers.resetMain()
      Dispatchers.setMain(testMain)
      try {
        val personThreads = ConcurrentLinkedQueue<String>()
        val personSearch: (List<QuickAddPerson>, String) -> List<QuickAddPerson> =
            { people, query ->
              personThreads.add(Thread.currentThread().name)
              PersonSearch.search(people, query)
            }
        val source =
            SummarySource(
                jobs,
                listOf(
                    summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2),
                    summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
                ),
            )
        val model =
            QuickAddViewModel(
                    source,
                    null,
                    false,
                    SavedStateHandle(),
                    PendingEntries(100),
                    personSearch,
                )
                .also { viewModels.add(it) }
        model.state.first { it.loaded && it.people.size == 2 }
        model.onQueryChange("سا")
        model.state.first { it.people.map { person -> person.name } == listOf("سارة") }

        personThreads.clear()
        source.summaries.value =
            listOf(
                summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2),
                summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
                summary(C3, "سامي", net = 0, openReceivable = 0, atHours = 3),
            )
        val updated =
            model.state.first { it.people.map { person -> person.name } == listOf("سامي", "سارة") }

        assertEquals(listOf("سامي", "سارة"), updated.people.map { it.name })
        assertTrue("the projection searched: $personThreads", personThreads.isNotEmpty())
        assertTrue(
            "no person search on the main thread: $personThreads",
            personThreads.none { it.startsWith("TestMain") },
        )
      } finally {
        // Stop the view model while its Main still runs: after resetMain, Main is Robolectric's
        // paused looper, and a join from tearDown would wait on it forever.
        withContext(NonCancellable) { stopViewModels() }
        Dispatchers.resetMain()
        executor.shutdownNow()
      }
    }
  }

  @Test
  fun aQueryTypedBeforeThePeopleLoadStillShowsItsRowsAfterTheyLoad() = runBlocking {
    withTimeout(5_000) {
      val source = SummarySource(jobs, emptyList())
      val model = model(source)
      model.onQueryChange("سار")
      model.state.first { it.loaded }

      source.summaries.value =
          listOf(
              summary(C1, "خالد", net = 0, openReceivable = 0, atHours = 2),
              summary(C2, "سارة", net = 0, openReceivable = 0, atHours = 1),
          )
      val picked = model.state.first { it.people.map { person -> person.name } == listOf("سارة") }

      assertEquals(listOf("سارة"), picked.people.map { it.name })
    }
  }

  /** A summary-ready source; the whole-store view no longer exists (ticket 168). */
  private class SummarySource(
      val jobs: CoroutineScope,
      summaries: List<ContactSummaryEntity>,
      val person: LedgerView? = null,
      val personGate: CompletableDeferred<Unit>? = null,
      val view: (HoldingStore) -> LedgerView? = { person },
  ) : QuickAddSource {
    val store = HoldingStore(jobs)
    val appended
      get() = store.appended

    override val summaries = MutableStateFlow<List<ContactSummaryEntity>?>(summaries)
    override val summaryReady = MutableStateFlow(true)
    override val permissions = flowOf(emptyMap<String, Boolean>())
    override val blocked = flowOf(false)

    override suspend fun personView(contactId: String): LedgerView? {
      personGate?.await()
      return view(store)
    }

    override suspend fun isRecorded(entryId: String) =
        store.holds.flatten().any { it.entityId == entryId }

    override fun open(): QuickAddStore = store
  }

  private fun summary(
      id: String,
      name: String,
      net: Long,
      openReceivable: Long,
      atHours: Int,
  ): ContactSummaryEntity {
    val at = Instant.parse("2026-09-01T00:00:00Z").plusSeconds(atHours * 3_600L)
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

  private fun debt(id: String, contactId: String, amount: Long, at: String): DebtView =
      DebtView(
          id = id,
          contactId = contactId,
          direction = Direction.RECEIVABLE,
          amount = Cents(amount),
          paid = Cents.ZERO,
          confirmedRemaining = Cents(amount),
          remaining = Cents(amount),
          version = 1,
          pending = false,
          hasPendingPayments = false,
          note = "",
          dueDate = null,
          createdAt = Instant.parse(at),
          createdBy = "",
          operationId = "op-$id",
      )

  private fun contact(id: String, name: String) =
      ContactView(
          id = id,
          name = name,
          phone = "0599000000",
          category = "",
          note = "",
          version = 1,
          pending = false,
          createdAt = Instant.parse("2026-09-01T00:00:00Z"),
          createdBy = "",
          operationId = "op-$id",
          kind = ContactKind.CUSTOMER,
      )

  private fun ledger(vararg contacts: ContactView) =
      LedgerView(
          contacts = contacts.toList(),
          archivedContacts = emptyList(),
          debts = emptyList(),
          payments = emptyList(),
          receivable = Cents.ZERO,
          payable = Cents.ZERO,
          confirmedReceivable = Cents.ZERO,
          confirmedPayable = Cents.ZERO,
          pendingContacts = 0,
          pendingDebts = 0,
          pendingPayments = 0,
          excludedOperations = emptySet(),
      )
}
