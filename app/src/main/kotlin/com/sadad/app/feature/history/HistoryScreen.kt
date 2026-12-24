package com.sadad.app.feature.history

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.export.StatementFormat
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.requireGraph
import com.sadad.app.ui.ShowSnackbar
import com.sadad.app.ui.components.ActiveFilterChip
import com.sadad.app.ui.components.ButtonsRow
import com.sadad.app.ui.components.CentredEmpty
import com.sadad.app.ui.components.Chip
import com.sadad.app.ui.components.ChipRow
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.MovementRow
import com.sadad.app.ui.components.SadadFieldHint
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.formatDayMonth
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.formatSignedAmount
import com.sadad.app.ui.components.formatTime
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.ledger.Cents
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object HistoryTags {
  const val SEARCH = "history:search"
  const val FILTER = "history:filter"
  /** The chip naming a period other than today; tapping it goes back to today. */
  const val PERIOD = "history:period"
  const val KIND = "history:kind"
  const val SORT_NEWEST = "history:sort:newest"
  const val SORT_OLDEST = "history:sort:oldest"
  const val TOTALS = "history:totals"
  const val MOVEMENTS = "history:movements"
  const val EXPORT = "history:export"
  const val LOADING = "history:loading"
  const val PERIOD_DAY = "history:period:day"
  const val PERIOD_WEEK = "history:period:week"
  const val PERIOD_MONTH = "history:period:month"
  const val PERIOD_YEAR = "history:period:year"
  const val PERIOD_ALL = "history:period:all"
  const val PERIOD_CUSTOM = "history:period:custom"
}

@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
    onOpenContact: (String) -> Unit = {},
    historyViewModel: HistoryViewModel = historyViewModel(),
) {
  val state by historyViewModel.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val savePdf =
      rememberLauncherForActivityResult(
          ActivityResultContracts.CreateDocument(StatementFormat.PDF.mimeType)
      ) { uri ->
        if (uri != null) historyViewModel.saveStatement(context, uri, StatementFormat.PDF)
      }
  val saveXlsx =
      rememberLauncherForActivityResult(
          ActivityResultContracts.CreateDocument(StatementFormat.XLSX.mimeType)
      ) { uri ->
        if (uri != null) historyViewModel.saveStatement(context, uri, StatementFormat.XLSX)
      }
  HistoryContent(
      state = state,
      onQuery = historyViewModel::setQuery,
      onClearKind = historyViewModel::clearKind,
      onNewestFirst = historyViewModel::setNewestFirst,
      onPresetSelected = historyViewModel::selectPreset,
      onCustomRange = historyViewModel::selectCustom,
      onOpenContact = onOpenContact,
      onDismissExportResult = historyViewModel::dismissExportResult,
      onSaveStatement = { format ->
        AppLock.get(context).skipNextLock()
        val name = context.getString(R.string.history_statement_name)
        when (format) {
          StatementFormat.PDF -> savePdf.launch(name)
          StatementFormat.XLSX -> saveXlsx.launch(name)
        }
      },
      modifier = modifier,
  )
}

@Composable
fun HistoryContent(
    state: HistoryUiState,
    onNewestFirst: (Boolean) -> Unit,
    onPresetSelected: (PeriodPreset) -> Unit,
    onCustomRange: (LocalDate, LocalDate) -> Unit,
    onOpenContact: (String) -> Unit,
    onSaveStatement: (StatementFormat) -> Unit,
    modifier: Modifier = Modifier,
    onDismissExportResult: () -> Unit = {},
    onQuery: (String) -> Unit = {},
    onClearKind: () -> Unit = {},
) {
  var choosingFormat by rememberSaveable { mutableStateOf(false) }
  ShowSnackbar(
      message = state.error ?: if (state.saved) stringResource(R.string.history_saved) else null,
      onShown = onDismissExportResult,
  )
  val list = rememberLazyListState()
  Box(modifier.fillMaxSize().sadadPageBackground()) {
    Column(Modifier.fillMaxSize()) {
      LazyColumn(
          state = list,
          modifier = Modifier.fillMaxSize().testTag(HistoryTags.MOVEMENTS),
          // The bottom clears the export button, so the last amount is never under it.
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
          verticalArrangement = Arrangement.spacedBy(SegmentedGap),
      ) {
        item(key = "filters") {
          HistoryFilters(
              state,
              onQuery,
              onClearKind,
              onNewestFirst,
              onPresetSelected,
              onCustomRange,
          )
        }
        if (state.totals != null) item(key = "totals") { MonthTotalsCard(state.totals) }
        if (!state.loaded && state.movements.isEmpty()) {
          item(key = "loading") {
            // The rows are still being read: a thin bar, not an empty history.
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp).testTag(HistoryTags.LOADING),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
          }
        }
        if (state.loaded && state.movements.isEmpty()) {
          // Nothing names the period at its default, so today's heading stays on an empty day.
          if (state.period == Period.Day(state.today) && state.query.isEmpty()) {
            item(key = "day:${state.today}") { DayHeading(state.today, state.today) }
          }
          item(key = "empty") {
            // Most of the page under the filters, so the line sits near its middle, not at the top.
            CentredEmpty(
                stringResource(
                    // A search that misses says nothing about the day's Debts or Payments.
                    when (state.kind.takeIf { state.query.isBlank() }) {
                      MovementKind.DEBT -> R.string.history_empty_debts
                      MovementKind.PAYMENT -> R.string.history_empty_payments
                      null -> R.string.history_empty_title
                    }
                ),
                modifier = Modifier.fillMaxWidth().fillParentMaxHeight(0.6f),
            )
          }
        }
        for ((day, rows) in movementDays(state.movements)) {
          item(key = "day:$day") { DayHeading(day, state.today) }
          itemsIndexed(rows, key = { _, it -> "${it.kind}:${it.id}" }) { index, movement ->
            HistoryMovementRow(movement, index, rows.size, onOpenContact)
          }
        }
      }
    }
    ExportFab(
        expanded = !list.canScrollBackward,
        onClick = { choosingFormat = true },
        // The physical right in the Arabic layout, as on People.
        modifier = Modifier.align(AbsoluteAlignment.BottomRight).padding(16.dp),
    )
  }
  if (choosingFormat) {
    FormatDialog(
        onDismiss = { choosingFormat = false },
        onChoose = {
          choosingFormat = false
          onSaveStatement(it)
        },
    )
  }
}

/** A day group's one heading line; today's says so. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayHeading(day: LocalDate, today: LocalDate) {
  Text(
      if (day == today) stringResource(R.string.history_today_heading, formatDayMonth(day))
      else DAY_FORMAT.format(day),
      style = MaterialTheme.typography.titleMediumEmphasized,
      color = MaterialTheme.colorScheme.onSurface,
      modifier =
          Modifier.padding(top = 12.dp, bottom = 4.dp).testTag("history:day:$day").semantics {
            heading()
          },
  )
}

/** The search field with its filter button, a chip for a period other than today, and the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryFilters(
    state: HistoryUiState,
    onQuery: (String) -> Unit,
    onClearKind: () -> Unit,
    onNewestFirst: (Boolean) -> Unit,
    onPreset: (PeriodPreset) -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
) {
  var sheet by rememberSaveable { mutableStateOf(false) }
  var picking by rememberSaveable { mutableStateOf(false) }
  val hint = stringResource(R.string.people_search)
  val label = stringResource(R.string.people_search_label)
  val container = MaterialTheme.colorScheme.surfaceContainerHigh
  // The field owns its text: a value that comes back through the view model arrives late, and the
  // cursor jumps while the owner types. Only a reset to empty flows back in.
  var text by rememberSaveable { mutableStateOf(state.query) }
  LaunchedEffect(state.query) { if (state.query.isEmpty()) text = "" }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SearchBar(
        inputField = {
          SearchBarDefaults.InputField(
              query = text,
              onQueryChange = {
                text = it
                onQuery(it)
              },
              onSearch = {},
              expanded = false,
              onExpandedChange = {},
              placeholder = { Text(hint, maxLines = 1) },
              leadingIcon = {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null)
              },
              trailingIcon = {
                val filter = stringResource(R.string.history_filter_open)
                IconButton(
                    onClick = { sheet = true },
                    modifier =
                        Modifier.testTag(HistoryTags.FILTER).semantics {
                          contentDescription = filter
                        },
                ) {
                  Icon(painterResource(R.drawable.ic_filter_alt), contentDescription = null)
                }
              },
              colors =
                  SearchBarDefaults.inputFieldColors(
                      focusedContainerColor = container,
                      unfocusedContainerColor = container,
                  ),
              modifier =
                  Modifier.fillMaxWidth().testTag(HistoryTags.SEARCH).semantics {
                    contentDescription = label
                    this[SadadFieldHint] = hint
                  },
          )
        },
        expanded = false,
        onExpandedChange = {},
        colors = SearchBarDefaults.colors(containerColor = container),
        windowInsets = WindowInsets(0),
        modifier = Modifier.fillMaxWidth(),
    ) {}
    val otherPeriod = state.period != Period.Day(state.today)
    if (otherPeriod || state.kind != null) {
      ButtonsRow {
        if (otherPeriod) {
          // [periodLabel] calls every day «اليوم», so another day is named by its date.
          val period = state.period
          ActiveFilterChip(
              if (period is Period.Day) DAY_FORMAT.format(period.date)
              else periodLabel(LocalContext.current, period),
              onClear = { onPreset(PeriodPreset.DAY) },
              modifier = Modifier.testTag(HistoryTags.PERIOD),
          )
        }
        state.kind?.let { kind ->
          ActiveFilterChip(
              stringResource(
                  if (kind == MovementKind.DEBT) R.string.home_today_debts
                  else R.string.home_today_collected
              ),
              onClear = onClearKind,
              modifier = Modifier.testTag(HistoryTags.KIND),
          )
        }
      }
    }
  }
  if (sheet) {
    ModalBottomSheet(onDismissRequest = { sheet = false }) {
      Column(
          Modifier.fillMaxWidth().padding(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SheetHeading(R.string.history_sheet_period)
        ChipRow(
            chips =
                listOf<Chip<PeriodPreset?>>(
                    Chip(PeriodPreset.DAY, stringResource(R.string.history_period_day)),
                    Chip(PeriodPreset.WEEK, stringResource(R.string.history_period_week)),
                    Chip(PeriodPreset.MONTH, stringResource(R.string.history_period_month)),
                    Chip(null, stringResource(R.string.history_filter_custom)),
                ),
            selected = state.period.preset,
            onSelect = { preset ->
              sheet = false
              if (preset == null) picking = true else onPreset(preset)
            },
            tagFor = { preset ->
              when (preset) {
                PeriodPreset.DAY -> HistoryTags.PERIOD_DAY
                PeriodPreset.WEEK -> HistoryTags.PERIOD_WEEK
                PeriodPreset.MONTH -> HistoryTags.PERIOD_MONTH
                PeriodPreset.YEAR -> HistoryTags.PERIOD_YEAR
                PeriodPreset.ALL -> HistoryTags.PERIOD_ALL
                null -> HistoryTags.PERIOD_CUSTOM
              }
            },
        )
        SheetHeading(R.string.history_sheet_sort)
        ChipRow(
            chips =
                listOf(
                    Chip(true, stringResource(R.string.contacts_newest)),
                    Chip(false, stringResource(R.string.contacts_oldest)),
                ),
            selected = state.newestFirst,
            onSelect = {
              sheet = false
              onNewestFirst(it)
            },
            tagFor = { if (it) HistoryTags.SORT_NEWEST else HistoryTags.SORT_OLDEST },
        )
      }
    }
  }
  if (picking) {
    CustomRangeDialog(
        state.period as? Period.Custom,
        onDismiss = { picking = false },
        onConfirm = { from, to ->
          picking = false
          onCustom(from, to)
        },
    )
  }
}

@Composable
private fun SheetHeading(title: Int) {
  Text(
      stringResource(title),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp),
  )
}

/** The month's receivable Debts, collected Payments and net: only a net below zero has a sign. */
@Composable
private fun MonthTotalsCard(totals: MonthTotals) {
  Row(
      Modifier.fillMaxWidth().padding(top = 8.dp).testTag(HistoryTags.TOTALS),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TotalTile(R.string.home_month_debts, totals.debts, Modifier.weight(1f))
    TotalTile(R.string.home_month_collection, totals.collected, Modifier.weight(1f))
    TotalTile(R.string.history_month_net, totals.net, Modifier.weight(1f))
  }
}

@Composable
private fun TotalTile(label: Int, cents: Cents, modifier: Modifier) {
  Surface(
      modifier = modifier,
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
          stringResource(label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      MoneyText(
          if (cents < Cents.ZERO) formatSignedAmount(cents) else formatShekels(cents),
          style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Composable
private fun HistoryMovementRow(
    movement: HistoryMovement,
    index: Int,
    count: Int,
    onOpen: (String) -> Unit,
) {
  val open = stringResource(R.string.history_person_open, movement.name)
  MovementRow(
      name = movement.name,
      kind = movement.kind,
      amount = movement.amount,
      // The day is the group's header; the row says only the time.
      time = formatTime(movement.createdAt),
      index = index,
      count = count,
      pending = movement.pending,
      onClick = { onOpen(movement.contactId) },
      modifier =
          Modifier.fillMaxWidth().testTag("history:movement:${movement.id}").semantics {
            onClick(label = open) {
              onOpen(movement.contactId)
              true
            }
          },
  )
}

/** Movements under their local day, in the list's order: each day is one segmented group. */
internal fun movementDays(
    movements: List<HistoryMovement>,
    zone: ZoneId = ZoneId.systemDefault(),
): Map<LocalDate, List<HistoryMovement>> = movements.groupBy {
  it.createdAt.atZone(zone).toLocalDate()
}

/** Export as the screen's M3 extended FAB; it shrinks to its icon once the list scrolls. */
@Composable
private fun ExportFab(expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val label = stringResource(R.string.history_export_button)
  ExtendedFloatingActionButton(
      text = { Text(label) },
      icon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
      expanded = expanded,
      onClick = onClick,
      modifier =
          modifier.testTag(HistoryTags.EXPORT).clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
          },
  )
}

@Composable
private fun FormatDialog(onDismiss: () -> Unit, onChoose: (StatementFormat) -> Unit) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.history_format_title)) },
      text = { Text(stringResource(R.string.history_export_detail)) },
      confirmButton = {
        TextButton(onClick = { onChoose(StatementFormat.PDF) }) {
          Text(stringResource(R.string.history_format_pdf))
        }
      },
      dismissButton = {
        ButtonsRow {
          TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_cancel)) }
          TextButton(onClick = { onChoose(StatementFormat.XLSX) }) {
            Text(stringResource(R.string.history_format_xlsx))
          }
        }
      },
  )
}

/** The period's Arabic label, shared by the heading and the statement's header. */
internal fun periodLabel(context: Context, period: Period): String =
    when (period) {
      is Period.Day -> context.getString(R.string.history_period_day)
      is Period.Week -> context.getString(R.string.history_period_week)
      is Period.Month -> context.getString(R.string.history_period_month)
      is Period.Year -> context.getString(R.string.history_period_year)
      Period.All -> context.getString(R.string.history_period_all)
      is Period.Custom ->
          if (period.from == period.to) DAY_FORMAT.format(period.from)
          else
              context.getString(
                  R.string.history_period_custom_range,
                  DAY_FORMAT.format(period.from),
                  DAY_FORMAT.format(period.to),
              )
    }

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)

@Composable
private fun historyViewModel(): HistoryViewModel {
  val graph = requireGraph()
  return viewModel(
      factory =
          viewModelFactory {
            initializer { HistoryViewModel(graph.statementSource(), createSavedStateHandle()) }
          }
  )
}
