package com.sadad.app.feature.home

import com.sadad.app.AppGraph
import com.sadad.app.data.session.Account
import com.sadad.app.data.session.StoreScope
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.history.HistoryMovement
import com.sadad.app.feature.history.Period
import com.sadad.app.feature.history.bounds
import com.sadad.app.feature.history.historyMovements
import com.sadad.ledger.Cents
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Everything Home draws from Room for one day, queued entries included. */
data class HomeRoomData(
    /** Every Movement of the day, newest first: the Statement's rows for the same day. */
    val movements: List<HistoryMovement>,
    /** Every Debt in [movements], supplier ones too. */
    val debts: Cents,
    /** Every Payment in [movements]. */
    val collected: Cents,
    /** All unpaid money of any day: the positive nets of the stored person summaries. */
    val owedToStore: Cents,
    /** The negative nets: customers who overpaid, and supplier balances. */
    val storeOwes: Cents,
    /** No person in the store's summary: a new store. */
    val empty: Boolean,
)

/** What Home reads: the open store, its sync state and its lease. */
interface HomeSource {
  val current: Flow<StoreScope?>

  fun syncStatus(storeUserId: String): Flow<SyncStatus>

  /** When the store's offline lease ends, in epoch millis; null without one. */
  fun offlineUntil(account: Account): Long?

  /** The pull to refresh on Home starts one pass for the open store. */
  fun refresh()

  /** True once the summary table is filled (or needed no fill); loading until then. */
  fun summaryReady(scope: StoreScope): Flow<Boolean>

  /** [today]'s Movements and figures in [zone], plus whether the store has anyone yet. */
  fun roomData(scope: StoreScope, today: LocalDate, zone: ZoneId): Flow<HomeRoomData>
}

fun AppGraph.homeSource(): HomeSource {
  val graph = this
  return object : HomeSource {
    override val current = graph.current

    override fun syncStatus(storeUserId: String) = graph.syncStatus(storeUserId)

    override fun offlineUntil(account: Account) = graph.offlineUntil(account)

    override fun refresh() {
      graph.current.value?.account?.storeUserId?.let(graph::refresh)
    }

    override fun summaryReady(scope: StoreScope) = scope.repository.summaryReady

    override fun roomData(scope: StoreScope, today: LocalDate, zone: ZoneId): Flow<HomeRoomData> {
      // The Statement's own day read and rows, so Home and the Statement never disagree.
      val bounds = Period.Day(today).bounds(zone)
      val summaries = scope.database.contactSummaryDao()
      return combine(
          scope.personLedger.period(bounds.from, bounds.to),
          summaries.observeCount(),
          summaries.owedTotal(),
          summaries.owesTotal(),
      ) { view, people, owed, owes ->
        val movements = historyMovements(view, bounds, newestFirst = true)
        // Not monthTotals: the Statement's month counts customers only, the tiles every row below.
        fun sum(kind: MovementKind) =
            movements
                .filter { it.kind == kind }
                .fold(Cents.ZERO) { total, row -> total + row.amount }
        HomeRoomData(
            movements,
            debts = sum(MovementKind.DEBT),
            collected = sum(MovementKind.PAYMENT),
            owedToStore = Cents(owed),
            storeOwes = Cents(owes),
            empty = people == 0,
        )
      }
    }
  }
}
