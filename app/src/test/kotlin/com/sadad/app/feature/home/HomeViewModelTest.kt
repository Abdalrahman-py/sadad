package com.sadad.app.feature.home

import androidx.lifecycle.viewModelScope
import com.sadad.app.data.db.Events
import com.sadad.app.data.session.Account
import com.sadad.app.data.session.StoreScope
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contacts.contactId
import com.sadad.app.feature.contacts.seedCommands
import com.sadad.app.testing.TestGraph
import com.sadad.app.testing.seedDebt
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.PaymentMethod
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What Home says: everything unpaid both ways, the day's Debts and Payments, and every Movement of
 * the day newest first, the first five shown until the list is expanded. Yesterday never comes in,
 * a new day starts from nothing, and a store with people but nothing today is not a new store.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class HomeViewModelTest {
  @get:Rule val main = MainDispatcherRule()
  private val zone: ZoneId = ZoneId.of("Asia/Jerusalem")
  private val today: LocalDate = LocalDate.of(2026, 12, 14)

  @Test
  fun todaysListAndTilesHoldOnlyTodayAndTheHeroHoldsEverythingUnpaid() = runTest {
    TestGraph.signedIn().use { fixture ->
      val customer = contactId(1)
      val supplier = contactId(2)
      val yesterdayDebt = contactId(11)
      val morningDebt = contactId(12)
      val supplierDebt = contactId(13)
      val payment = contactId(21)
      fixture.seedCommands(
          listOf(person(customer, "سامي"), person(supplier, "مخبز الأمل", ContactKind.SUPPLIER)) +
              listOf(
                  debt(customer, yesterdayDebt, 40_000, today.minusDays(1).at(23, 30)),
                  debt(customer, morningDebt, 25_000, today.at(9, 0)),
                  debt(supplier, supplierDebt, 90_000, today.at(10, 0), Direction.PAYABLE),
                  pay(yesterdayDebt, payment, 15_000, today.at(11, 0)),
                  pay(supplierDebt, contactId(22), 10_000, today.at(11, 30)),
              )
      )

      val model = fixture.home(MovableClock(today.at(12, 0), zone))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      val state = model.state.first { it.loaded && it.movements.size == 4 }

      assertEquals(
          "newest first, yesterday's Debt left out",
          listOf(contactId(22), payment, supplierDebt, morningDebt),
          state.movements.map { it.id },
      )
      assertEquals(MovementKind.PAYMENT, state.movements.first().kind)
      assertEquals("مخبز الأمل", state.movements.first().name)
      assertEquals("the supplier's Debt is not a customer Debt", Cents(25_000), state.debts)
      assertEquals("nor is the Payment to the supplier", Cents(15_000), state.collected)
      assertEquals("any day's Debts, less what was paid", Cents(50_000), state.owedToStore)
      assertEquals("what is left of the supplier's", Cents(80_000), state.storeOwes)
      assertEquals(today, state.today)
      assertFalse(state.empty)
    }
  }

  @Test
  fun anOverpaidCustomersCreditIsWhatTheStoreOwes() = runTest {
    TestGraph.signedIn().use { fixture ->
      val customer = contactId(1)
      val owed = contactId(11)
      val paidAt = today.at(11, 0)
      // 140 paid against 100: the extra 40 is kept as a credit Debt, written at the same instant.
      val credit =
          Commands.debtCreate(
              Events.origin,
              paidAt,
              contactId = customer,
              direction = Direction.PAYABLE,
              amount = Cents(4_000),
              debtOrigin = DebtOrigin.OVERPAYMENT,
              entityId = contactId(12),
          )
      fixture.seedCommands(
          listOf(
              person(customer, "سامي"),
              debt(customer, owed, 10_000, today.at(9, 0)),
              pay(owed, contactId(21), 10_000, paidAt),
              credit,
          )
      )

      val model = fixture.home(MovableClock(today.at(12, 0), zone))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      val state = model.state.first { it.loaded && it.storeOwes == Cents(4_000) }

      assertEquals(Cents.ZERO, state.owedToStore)
      assertEquals("the credit is part of the Payment, not a Debt", Cents(10_000), state.debts)
    }
  }

  @Test
  fun aQueuedDebtIsOnTodaysListAndInTheFigures() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val model = fixture.home(MovableClock(Instant.now(), ZoneId.systemDefault()))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      val person =
          store.repository
              .addContact("سامي", null, null, null, null, ContactKind.CUSTOMER)
              .getOrThrow()
      store.seedDebt(person, amount = Cents(5_000))

      // The list and the stored summary are two reads, so wait for both.
      val state = model.state.first { it.movements.isNotEmpty() && it.owedToStore == Cents(5_000) }

      assertTrue("still in the queue", state.movements.single().pending)
      assertEquals(Cents(5_000), state.debts)
    }
  }

  /** Ticket 252: the entry counts during its undo window, «تراجع» takes it back, once after. */
  @Test
  fun aHeldDebtIsOnTodaysListAndInTheFiguresAndUndoTakesItBack() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      // Offline, so the banner says how many rows are queued: a held one is not.
      val model =
          fixture.home(
              MovableClock(Instant.now(), ZoneId.systemDefault()),
              MutableStateFlow(SyncStatus.Offline),
          )
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      val person =
          store.repository
              .addContact("سامي", null, null, null, null, ContactKind.CUSTOMER)
              .getOrThrow()
      val held =
          Commands.debtCreate(
              checkNotNull(store.origin()),
              Instant.now(),
              person,
              Direction.RECEIVABLE,
              Cents(5_000),
          )

      store.outbox.hold(listOf(held))
      val state = model.state.first { it.movements.isNotEmpty() && it.owedToStore == Cents(5_000) }
      assertTrue(state.movements.single().pending)
      assertEquals(Cents(5_000), state.debts)
      assertEquals("only the person", 1, model.state.first { it.offline != null }.offline?.queued)

      store.outbox.discardHeld(listOf(held.operationId))
      model.state.first {
        it.movements.isEmpty() && it.owedToStore == Cents.ZERO && it.debts == Cents.ZERO
      }

      store.outbox.hold(listOf(held))
      store.outbox.release(listOf(held.operationId))
      val after =
          model.state.first {
            it.offline?.queued == 2 &&
                it.movements.isNotEmpty() &&
                it.owedToStore == Cents(5_000)
          }
      assertTrue(after.movements.single().pending)
      assertEquals(Cents(5_000), after.debts)
    }
  }

  @Test
  fun afterMidnightTheListAndFiguresStartFromNothing() = runTest {
    TestGraph.signedIn().use { fixture ->
      val customer = contactId(1)
      fixture.seedCommands(
          listOf(person(customer, "هدى"), debt(customer, contactId(11), 5_000, today.at(22, 0)))
      )
      val clock = MovableClock(today.at(23, 0), zone)
      val model = fixture.home(clock)
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      model.state.first { it.loaded && it.movements.size == 1 }

      clock.now = clock.now.plus(Duration.ofHours(2))
      val follow = launch { model.followToday() }
      runCurrent()
      follow.cancel()

      val next = model.state.first { it.today == today.plusDays(1) && it.loaded }
      assertTrue("yesterday's Debt is not on the new day", next.movements.isEmpty())
      assertEquals(Cents.ZERO, next.debts)
      assertEquals(Cents.ZERO, next.collected)
      assertFalse("the store still has its person", next.empty)
    }
  }

  @Test
  fun fiveShowUntilExpandedAndCollapseBringsBackFive() = runTest {
    TestGraph.signedIn().use { fixture ->
      val customer = contactId(1)
      fixture.seedCommands(
          listOf(person(customer, "سامي")) +
              (1..7).map { hour -> debt(customer, contactId(10 + hour), 1_000L, today.at(hour, 0)) }
      )
      val model = fixture.home(MovableClock(today.at(12, 0), zone))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }

      val collapsed = model.state.first { it.loaded && it.movements.size == 7 }
      assertEquals(5, collapsed.shown.size)
      assertEquals("the newest five", collapsed.movements.take(5), collapsed.shown)

      model.toggleExpanded()
      assertEquals(7, model.state.first { it.expanded }.shown.size)

      model.toggleExpanded()
      assertEquals(5, model.state.first { !it.expanded }.shown.size)
    }
  }

  @Test
  fun peopleWithNothingTodayIsAnEmptyDayNotANewStore() = runTest {
    TestGraph.signedIn().use { fixture ->
      val customer = contactId(1)
      fixture.seedCommands(
          listOf(
              person(customer, "سامي"),
              debt(customer, contactId(11), 5_000, today.minusDays(1).at(12, 0)),
          )
      )
      val model = fixture.home(MovableClock(today.at(12, 0), zone))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }

      val state = model.state.first { it.loaded && !it.empty }

      assertTrue(state.movements.isEmpty())
      assertEquals(Cents.ZERO, state.debts)
      assertEquals(Cents.ZERO, state.collected)
    }
  }

  @Test
  fun aStoreWithNoPeopleIsEmpty() = runTest {
    TestGraph.signedIn().use { fixture ->
      val model = fixture.home(MovableClock(today.at(12, 0), zone))
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }

      assertTrue(model.state.first { it.loaded }.empty)
    }
  }

  @Test
  fun refreshAsksTheSourceOnceAndRefreshingFollowsRunningToIdle() = runTest {
    TestGraph.signedIn().use { fixture ->
      val status = MutableSharedFlow<SyncStatus>(replay = 1).apply { tryEmit(SyncStatus.Idle) }
      val refreshed = AtomicInteger()
      val real = fixture.graph.homeSource()
      val source =
          object : HomeSource by real {
            override fun syncStatus(storeUserId: String) = status

            override fun offlineUntil(account: Account): Long = LEASE_END.toEpochMilli()

            override fun refresh() {
              refreshed.incrementAndGet()
            }
          }
      val model = HomeViewModel(source).also { fixture.closeWithStore(it.viewModelScope) }
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      model.state.first { it.loaded }

      model.refresh()
      assertEquals("one pull, one pass", 1, refreshed.get())
      assertFalse(model.state.value.refreshing)

      status.emit(SyncStatus.Running)
      model.state.first { it.refreshing }
      status.emit(SyncStatus.Idle)
      assertFalse(model.state.first { !it.refreshing }.refreshing)

      // The background pass that runs while the app is open never shows the pull spinner.
      status.emit(SyncStatus.Running)
      assertFalse(model.state.value.refreshing)
    }
  }

  @Test
  fun whileSummaryIsNotReadyHomeShowsLoadingAndNeverAnEmptyStore() = runTest {
    TestGraph.signedIn().use { fixture ->
      val real = fixture.graph.homeSource()
      val source =
          object : HomeSource by real {
            override fun summaryReady(scope: StoreScope) = flowOf(false)

            override fun roomData(
                scope: StoreScope,
                today: LocalDate,
                zone: ZoneId,
            ): Flow<HomeRoomData> = flow {
              throw AssertionError("roomData must not be read while summaryReady is false")
            }
          }
      val model = HomeViewModel(source).also { fixture.closeWithStore(it.viewModelScope) }
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      runCurrent()

      assertFalse(model.state.value.loaded)
      assertFalse(model.state.value.empty)
    }
  }

  @Test
  fun beforeAStoreIsOpenTheStateIsNotLoaded() {
    val source =
        object : HomeSource {
          override val current = flowOf<StoreScope?>(null)

          override fun syncStatus(storeUserId: String) = flowOf<SyncStatus>(SyncStatus.Idle)

          override fun offlineUntil(account: Account): Long? = null

          override fun refresh() {}

          override fun summaryReady(scope: StoreScope): Flow<Boolean> = flow {
            throw AssertionError("no store, no summaryReady")
          }

          override fun roomData(
              scope: StoreScope,
              today: LocalDate,
              zone: ZoneId,
          ): Flow<HomeRoomData> = flow { throw AssertionError("no store, no roomData") }
        }
    assertFalse(HomeViewModel(source).state.value.loaded)
  }

  @Test
  fun aSyncStatusFlipOrAQueuedRowOnlyChangesTheBannerNotTheFigures() = runTest {
    TestGraph.signedIn().use { fixture ->
      val store = checkNotNull(fixture.graph.current.value)
      val status = MutableSharedFlow<SyncStatus>(replay = 1).apply { tryEmit(SyncStatus.Idle) }
      val model = fixture.home(MovableClock(Instant.now(), ZoneId.systemDefault()), status)
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
      val contact =
          store.repository
              .addContact("سامي", null, null, null, null, ContactKind.CUSTOMER)
              .getOrThrow()
      store.seedDebt(contact, amount = Cents(5_000))
      model.state.first { it.debts == Cents(5_000) }

      repeat(3) {
        status.emit(SyncStatus.Running)
        status.emit(SyncStatus.Idle)
      }
      status.emit(SyncStatus.Offline)
      assertEquals(
          HomeOffline(2, LEASE_END),
          model.state.first { it.offline?.queued == 2 }.offline,
      )
      status.emit(SyncStatus.Idle)
      model.state.first { it.offline == null }

      assertEquals("the figures never moved", Cents(5_000), model.state.value.debts)
    }
  }

  /* ------------------------------------------------------------------ builders */

  private fun TestGraph.home(
      clock: Clock,
      status: Flow<SyncStatus> = MutableStateFlow(SyncStatus.Idle),
  ): HomeViewModel {
    val real = graph.homeSource()
    val source =
        object : HomeSource by real {
          override fun syncStatus(storeUserId: String) = status

          override fun offlineUntil(account: Account): Long = LEASE_END.toEpochMilli()
        }
    return HomeViewModel(source, clock).also { closeWithStore(it.viewModelScope) }
  }

  private class MovableClock(@Volatile var now: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MovableClock(now, zone)

    override fun instant(): Instant = now
  }

  private fun LocalDate.at(hour: Int, minute: Int): Instant =
      atTime(hour, minute).atZone(zone).toInstant()

  private fun person(
      id: String,
      name: String,
      kind: ContactKind = ContactKind.CUSTOMER,
  ): LedgerCommand =
      Commands.contactCreate(
          Events.origin,
          today.minusDays(30).at(12, 0),
          name = name,
          kind = kind,
          entityId = id,
      )

  private fun debt(
      contactId: String,
      id: String,
      amount: Long,
      at: Instant,
      direction: Direction = Direction.RECEIVABLE,
  ): LedgerCommand =
      Commands.debtCreate(
          Events.origin,
          at,
          contactId = contactId,
          direction = direction,
          amount = Cents(amount),
          entityId = id,
      )

  private fun pay(debtId: String, id: String, amount: Long, at: Instant): LedgerCommand =
      Commands.paymentCreate(
          Events.origin,
          at,
          debtId = debtId,
          amount = Cents(amount),
          method = PaymentMethod.CASH,
          entityId = id,
      )

  private companion object {
    val LEASE_END: Instant = Instant.parse("2026-10-25T17:00:00Z")
  }
}
