package com.sadad.app.feature.history

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.R
import com.sadad.app.data.ledger.paymentMovements
import com.sadad.app.export.MovementKind
import com.sadad.app.export.StatementExport
import com.sadad.app.export.StatementFormat
import com.sadad.app.export.StatementHeader
import com.sadad.app.feature.quickadd.PersonSearch
import com.sadad.ledger.Cents
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One recorded debt or saved payment, including allocations across multiple debts. */
data class HistoryMovement(
    val id: String,
    val contactId: String,
    val name: String,
    val kind: MovementKind,
    val direction: Direction,
    val amount: Cents,
    val createdAt: Instant,
    val pending: Boolean,
)

/** A month's receivable Debts, collected Payments and what stays open, from the whole month. */
data class MonthTotals(val debts: Cents, val collected: Cents) {
  val net: Cents
    get() = debts - collected
}

data class HistoryUiState(
    val period: Period = Period.All,
    /** The day [period] is compared with: its movements are «اليوم». */
    val today: LocalDate = LocalDate.now(),
    val newestFirst: Boolean = true,
    val query: String = "",
    /** The one type listed; null lists both. */
    val kind: MovementKind? = null,
    /** Set while the period is a month, from every movement of it, not only the searched ones. */
    val totals: MonthTotals? = null,
    val movements: List<HistoryMovement> = emptyList(),
    val loaded: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
)

/** Read-only projection of visible debts and non-reversed payments, not raw ledger operations. */
internal fun historyMovements(
    view: LedgerView,
    bounds: PeriodBounds,
    newestFirst: Boolean,
): List<HistoryMovement> {
  val names = view.contacts.associate { it.id to it.name }
  val debts = view.debts.associateBy { it.id }
  val rows = mutableListOf<HistoryMovement>()
  for (payment in paymentMovements(view.payments.filter { !it.reversed }, debts)) {
    if (payment.createdAt !in bounds) continue
    val name = names[payment.contactId] ?: continue
    rows +=
        HistoryMovement(
            id = payment.id,
            contactId = payment.contactId,
            name = name,
            kind = MovementKind.PAYMENT,
            direction = payment.direction,
            amount = payment.amount,
            createdAt = payment.createdAt,
            pending = payment.pending,
        )
  }
  for (debt in view.debts) {
    // A Debt corrected to zero was deleted; a credit belongs to its payment.
    if (debt.amount == Cents.ZERO || debt.origin == DebtOrigin.OVERPAYMENT) continue
    if (debt.createdAt !in bounds) continue
    val name = names[debt.contactId] ?: continue
    rows +=
        HistoryMovement(
            id = debt.id,
            contactId = debt.contactId,
            name = name,
            kind = MovementKind.DEBT,
            direction = debt.direction,
            amount = debt.amount,
            createdAt = debt.createdAt,
            pending = debt.pending,
        )
  }
  val order = compareBy<HistoryMovement> { it.createdAt }.thenBy { it.id }
  return rows.sortedWith(if (newestFirst) order.reversed() else order)
}

internal fun monthTotals(movements: List<HistoryMovement>): MonthTotals {
  fun sum(kind: MovementKind) =
      movements
          .filter { it.kind == kind && it.direction == Direction.RECEIVABLE }
          .fold(Cents.ZERO) { total, row -> total + row.amount }
  return MonthTotals(sum(MovementKind.DEBT), sum(MovementKind.PAYMENT))
}

/** The movement feed follows the current store; period and order survive recreation. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val source: StatementSource,
    private val saved: SavedStateHandle,
    private val clock: Clock = Clock.systemDefaultZone(),
    /**
     * The period a first open shows. Once the user picks one, the saved filter wins, also across
     * tab switches.
     */
    initialPeriod: Period = Period.Day(LocalDate.now(clock)),
    /** One type alone, as Home's day rows ask; its chip clears it. */
    initialKind: MovementKind? = null,
) : ViewModel() {
  // Blank once cleared, so a restored entry does not bring the type back.
  private val kind =
      MutableStateFlow(
          (saved.get<String>(KIND) ?: initialKind?.name)
              ?.takeUnless(String::isBlank)
              ?.let(MovementKind::valueOf)
      )
  private val newestFirst = MutableStateFlow(saved.get<Boolean>(NEWEST_FIRST) ?: true)
  private val period =
      MutableStateFlow(
          saved.get<String>(PERIOD)?.takeUnless(String::isBlank)?.let { periodOf(it) }
              ?: initialPeriod
      )
  private val query = MutableStateFlow(saved.get<String>(QUERY) ?: "")
  private val export = MutableStateFlow(Export())

  /** A view with the period it was read for: the list never cuts it to another period's bounds. */
  private val periodView: Flow<Pair<Period, LedgerView?>> = period.flatMapLatest { period ->
    source.view(period.bounds(clock.zone)).map { view -> period to view }
  }

  private val narrowing = combine(query, kind, ::Pair)

  private val rows: StateFlow<HistoryUiState> =
      combine(periodView, newestFirst, period, narrowing, export) {
              (read, view),
              newestFirst,
              period,
              (query, kind),
              export ->
            val all =
                if (view == null) emptyList()
                else historyMovements(view, read.bounds(clock.zone), newestFirst)
            val needle = PersonSearch.normalize(query)
            HistoryUiState(
                newestFirst = newestFirst,
                period = period,
                today = LocalDate.now(clock),
                query = query,
                totals = if (read is Period.Month && view != null) monthTotals(all) else null,
                // The last period's list stays up, not loaded, until the new one is read.
                movements =
                    all.filter {
                      (kind == null || it.kind == kind) &&
                          (needle.isEmpty() || PersonSearch.normalize(it.name).contains(needle))
                    },
                kind = kind,
                loaded = view != null && read == period,
                saved = export.saved,
                error = export.error,
            )
          }
          .flowOn(Dispatchers.Default)
          .stateIn(
              viewModelScope,
              SharingStarted.Eagerly,
              HistoryUiState(
                  newestFirst = newestFirst.value,
                  period = period.value,
                  today = LocalDate.now(clock),
                  query = query.value,
                  kind = kind.value,
              ),
          )

  val state: StateFlow<HistoryUiState> = rows

  fun setQuery(value: String) {
    saved[QUERY] = value
    query.value = value
  }

  fun clearKind() {
    saved[KIND] = ""
    kind.value = null
  }

  fun setNewestFirst(value: Boolean) {
    saved[NEWEST_FIRST] = value
    newestFirst.value = value
  }

  fun selectPreset(preset: PeriodPreset) = select(periodOf(preset, LocalDate.now(clock)))

  fun selectCustom(from: LocalDate, to: LocalDate) = select(Period.Custom(from, to))

  fun select(value: Period) {
    saved[PERIOD] = value.encoded()
    period.value = value
  }

  /** Writes the whole statement for the chosen period to [uri], in the format the user picked. */
  /** The export's toast was shown: clear its result so it does not come back. */
  fun dismissExportResult() = export.update { it.copy(saved = false, error = null) }

  fun saveStatement(context: Context, uri: Uri, format: StatementFormat) {
    if (export.value.busy) return
    export.update { it.copy(busy = true, saved = false, error = null) }
    val chosen = period.value
    val bounds = chosen.bounds(clock.zone)
    viewModelScope.launch {
      runCatching {
        val latest = checkNotNull(source.latest()) { "no store is open" }
        if (latest.view.contacts.isEmpty()) return@runCatching false
        val account = latest.account
        val header =
            StatementHeader(
                store =
                    account.storeName.ifBlank { null }
                        ?: context.getString(R.string.history_default_store),
                owner = account.ownerName,
                periodLabel = periodLabel(context, chosen),
            )
        StatementExport.save(
            context = context,
            uri = uri,
            format = format,
            header = header,
            view = latest.view,
            contactId = null,
            from = bounds.from,
            to = bounds.to,
        )
        true
      }
          .onSuccess { written ->
            export.update {
              if (written) it.copy(busy = false, saved = true)
              else it.copy(busy = false, error = context.getString(R.string.history_export_empty))
            }
          }
          .onFailure { failure ->
            if (failure is CancellationException) throw failure
            export.update {
              it.copy(busy = false, error = context.getString(R.string.history_export_failed))
            }
          }
    }
  }

  fun consumeSaved() = export.update { it.copy(saved = false) }

  fun clearError() = export.update { it.copy(error = null) }

  private data class Export(
      val busy: Boolean = false,
      val saved: Boolean = false,
      val error: String? = null,
  )

  companion object {
    private const val NEWEST_FIRST = "history:newest-first"
    private const val PERIOD = "history:period"
    private const val QUERY = "history:query"
    private const val KIND = "history:kind"
  }
}
