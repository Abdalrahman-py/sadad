package com.sadad.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.data.ledger.OutboxState
import com.sadad.app.data.sync.SyncStatus
import com.sadad.app.feature.history.HistoryMovement
import com.sadad.ledger.Cents
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The offline banner: how many entries wait, and how long the store may keep recording. */
data class HomeOffline(val queued: Int, val leaseEndsAt: Instant?)

data class HomeUiState(
    /** The phone's calendar day the day's rows and the list belong to. */
    val today: LocalDate,
    /** Today's customer Debts. */
    val debts: Cents = Cents.ZERO,
    /** Today's Payments on customer Debts. */
    val collected: Cents = Cents.ZERO,
    /** Everything people still owe the store, whatever the day. */
    val owedToStore: Cents = Cents.ZERO,
    /** Everything the store still owes people. */
    val storeOwes: Cents = Cents.ZERO,
    /** Every Movement of today, newest first. */
    val movements: List<HistoryMovement> = emptyList(),
    /** True while «عرض الكل» has the whole day open in place. */
    val expanded: Boolean = false,
    /** No person yet: a new store, not a quiet day. */
    val empty: Boolean = false,
    val offline: HomeOffline? = null,
    /** True while the open store's sync pass is running: the pull to refresh indicator. */
    val refreshing: Boolean = false,
    /** False only before the summary table is ready, when the zeros above mean nothing yet. */
    val loaded: Boolean = true,
) {
  /** The rows drawn: the newest [HOME_ROWS], or the whole day once expanded. */
  val shown: List<HistoryMovement>
    get() = if (expanded) movements else movements.take(HOME_ROWS)
}

/** Home lists this many of today's Movements until «عرض الكل» opens the rest. */
const val HOME_ROWS: Int = 5

/**
 * Follows the open store's day: today's Movements and figures with the queue on top, and the
 * connection. Until the summary fill ends the screen shows its loading state. The rest only changes
 * the banner. Off screen it stops.
 */
class HomeViewModel
internal constructor(
    private val source: HomeSource,
    private val clock: Clock? = null,
) : ViewModel() {
  private data class Day(val today: LocalDate, val zone: ZoneId)

  private fun clockNow(): Clock = clock ?: Clock.systemDefaultZone()

  private fun dayNow(): Day {
    val current = clockNow()
    return Day(current.instant().atZone(current.zone).toLocalDate(), current.zone)
  }

  private val day = MutableStateFlow(dayNow())
  private val expanded = MutableStateFlow(false)

  /** «عرض الكل (N)» opens the whole day in place; the same control closes it. */
  fun toggleExpanded() = expanded.update { !it }

  /** The screen cancels this wait when hidden and restarts it on return; it wakes at midnight. */
  suspend fun followToday() {
    while (true) {
      day.value = dayNow()
      val current = clockNow()
      val now = current.instant().atZone(current.zone)
      val midnight = now.toLocalDate().plusDays(1).atStartOfDay(current.zone)
      delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1_000))
    }
  }

  /**
   * Set by a pull, cleared when a pass ends or sync is offline. The background pass that runs every
   * few seconds while the app is open must not drop the pull spinner over the hero each time.
   */
  private val pulled = MutableStateFlow(false)
  private var passRunning = false

  /** The pull to refresh on Home starts one pass for the open store; offline it ends at once. */
  fun refresh() {
    pulled.value = true
    source.refresh()
  }

  // The Room queries answer once the summary fill ends (summaryReady); a sync status flip never
  // reaches the heavy part.
  private val totals: Flow<HomeUiState> =
      combine(source.current, day) { scope, day -> scope to day }
          .flatMapLatest { (scope, day) ->
            if (scope == null) {
              flowOf(HomeUiState(today = day.today, loaded = false))
            } else {
              source.summaryReady(scope).flatMapLatest { ready ->
                if (ready) {
                  source.roomData(scope, day.today, day.zone).map { data ->
                    HomeUiState(
                        today = day.today,
                        debts = data.debts,
                        collected = data.collected,
                        owedToStore = data.owedToStore,
                        storeOwes = data.storeOwes,
                        movements = data.movements,
                        empty = data.empty,
                    )
                  }
                } else {
                  flowOf(HomeUiState(today = day.today, loaded = false))
                }
              }
            }
          }

  private data class Banner(val offline: HomeOffline?, val refreshing: Boolean)

  private val banner: Flow<Banner> =
      source.current.flatMapLatest { scope ->
        if (scope == null) {
          flowOf(Banner(null, false))
        } else {
          val statuses =
              source.syncStatus(scope.account.storeUserId).onEach {
                // shortcut: a pass too short to be seen Running leaves the flag set, so the next
                // background pass shows the spinner once; a pass id from the engine would fix it.
                if (it == SyncStatus.Running) passRunning = true
                else if (passRunning || it == SyncStatus.Offline) {
                  passRunning = false
                  pulled.value = false
                }
              }
          combine(scope.outbox.rows, statuses, pulled) { rows, status, pull ->
            val queued = rows.count { it.state == OutboxState.QUEUED }
            val offline = status == SyncStatus.Offline || !scope.isOnline()
            val leaseEndsAt = source.offlineUntil(scope.account)?.let(Instant::ofEpochMilli)
            Banner(
                offline = if (offline && queued > 0) HomeOffline(queued, leaseEndsAt) else null,
                // The spinner is the pass the owner pulled; offline never enters it.
                refreshing = pull && status == SyncStatus.Running,
            )
          }
        }
      }

  val state: StateFlow<HomeUiState> =
      combine(totals, banner, expanded) { totals, banner, expanded ->
            totals.copy(
                expanded = expanded,
                offline = banner.offline,
                refreshing = banner.refreshing,
            )
          }
          .flowOn(Dispatchers.Default)
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(5_000),
              HomeUiState(today = day.value.today, loaded = false),
          )
}
