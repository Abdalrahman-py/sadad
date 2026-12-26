package com.sadad.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.BalanceTone
import com.sadad.app.ui.components.CentredEmpty
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.MovementRow
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.formatTime
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.app.ui.components.segmentShape
import com.sadad.app.ui.components.toneColor
import com.sadad.app.ui.theme.bold
import com.sadad.ledger.Cents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The handles the screen tests and the a11y sweep hold on to. */
object HomeTags {
  const val SCREEN = "screen:home"
  const val HERO = "home:hero"
  const val DATE = "home:date"
  const val OWED = "home:owed"
  const val OWES = "home:owes"
  const val DEBTS = "home:debts"
  const val COLLECTED = "home:collected"
  const val SHOW_ALL = "home:show-all"
  const val YESTERDAY = "home:yesterday"
  const val OFFLINE = "home:offline"
  const val EMPTY = "home:empty"
  const val EMPTY_CTA = "home:empty-cta"

  fun movement(id: String) = "home:movement-$id"
}

/**
 * What people owe the store in a solid card and what the store owes in a row under it; then today:
 * the date, the day's Debts and Payments in two rows, and the day's newest Movements, opened in
 * place to the whole day. A new store sees how to start instead, and a store that cannot reach the
 * server is told how many entries wait and until when it may keep recording.
 */
@Composable
fun HomeScreen(
    onOpenContact: (String) -> Unit = {},
    onRecord: () -> Unit = {},
    onOpenYesterday: () -> Unit = {},
    onOpenToday: (MovementKind) -> Unit = {},
    viewModel: HomeViewModel = homeViewModel(),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(viewModel, lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.followToday() }
  }
  HomeContent(
      state = state,
      onOpenContact = onOpenContact,
      onRecord = onRecord,
      onOpenYesterday = onOpenYesterday,
      onOpenToday = onOpenToday,
      onToggleExpanded = viewModel::toggleExpanded,
      onRefresh = viewModel::refresh,
  )
}

@Composable
private fun homeViewModel(): HomeViewModel {
  val graph = requireGraph()
  return viewModel(factory = viewModelFactory { initializer { HomeViewModel(graph.homeSource()) } })
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeContent(
    state: HomeUiState,
    onOpenContact: (String) -> Unit = {},
    onRecord: () -> Unit = {},
    onOpenYesterday: () -> Unit = {},
    onToggleExpanded: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenToday: (MovementKind) -> Unit = {},
) {
  Column(Modifier.fillMaxSize().sadadPageBackground().testTag(HomeTags.SCREEN)) {
    if (!state.loaded) {
      val loading = stringResource(R.string.home_loading)
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.semantics { contentDescription = loading })
      }
      return@Column
    }
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh) {
      BoxWithConstraints {
        val page = maxHeight
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          state.offline?.let { OfflineBanner(it) }
          if (state.empty) {
            // The scroll column has no height of its own: the block takes the page's (less the
            // column's 28dp padding) to sit in its middle.
            EmptyStart(onRecord, Modifier.fillMaxWidth().heightIn(min = page - 28.dp))
          } else {
            Hero(state, onOpenToday)
            TodayList(state, onOpenContact, onOpenYesterday, onToggleExpanded)
          }
        }
      }
    }
  }
}

@Composable
private fun TodayList(
    state: HomeUiState,
    onOpenContact: (String) -> Unit,
    onOpenYesterday: () -> Unit,
    onToggleExpanded: () -> Unit,
) {
  val rows = state.shown
  Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
    TodayHeader(state, onOpenYesterday, onToggleExpanded)
    rows.forEachIndexed { index, movement ->
      MovementRow(
          name = movement.name,
          kind = movement.kind,
          amount = movement.amount,
          time = formatTime(movement.createdAt),
          index = index,
          count = rows.size,
          pending = movement.pending,
          onClick = { onOpenContact(movement.contactId) },
          modifier = Modifier.testTag(HomeTags.movement(movement.id)),
      )
    }
  }
}

/* ---------------------------------------------------------------- offline */

@Composable
private fun OfflineBanner(offline: HomeOffline) {
  Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = MaterialTheme.shapes.medium,
      modifier = Modifier.fillMaxWidth().testTag(HomeTags.OFFLINE),
  ) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(painterResource(R.drawable.ic_cloud_off), contentDescription = null)
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.home_offline_title, entriesLabel(offline.queued)),
            style = MaterialTheme.typography.titleSmall,
        )
        val until = offline.leaseEndsAt
        Text(
            if (until == null) stringResource(R.string.home_offline_body_no_time)
            else stringResource(R.string.home_offline_body, clockTime(until.toEpochMilli())),
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

/* ------------------------------------------------------------------- hero */

/**
 * What people owe the store alone in the solid card, what the store owes as a plain row under it,
 * then today's date and its two rows.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(state: HomeUiState, onOpenToday: (MovementKind) -> Unit) {
  val type = MaterialTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Surface(
          shape = RoundedCornerShape(28.dp),
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.fillMaxWidth().testTag(HomeTags.HERO),
      ) {
        Column(
            Modifier.padding(24.dp).testTag(HomeTags.OWED).semantics(mergeDescendants = true) {}
        ) {
          Text(
              stringResource(R.string.home_owed_to_store),
              style = type.titleLargeEmphasized.bold(),
          )
          MoneyText(state.owedToStore, style = type.displayLargeEmphasized, oneLine = true)
        }
      }
      LabelAndAmount(
          Modifier.padding(horizontal = 24.dp, vertical = 12.dp).testTag(HomeTags.OWES).semantics(
              mergeDescendants = true
          ) {}
      ) {
        Text(stringResource(R.string.home_store_owes), style = type.titleLargeEmphasized.bold())
        MoneyText(state.storeOwes, style = type.headlineMediumEmphasized, oneLine = true)
      }
    }
    // Under the card, not on it: the date belongs to today's figures, not to the balances.
    Text(
        dayName(state.today),
        style = type.titleLargeEmphasized.bold(),
        modifier = Modifier.padding(start = 24.dp).testTag(HomeTags.DATE),
    )
    Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
      DayRow(
          0,
          MovementKind.DEBT,
          state.debts,
          stringResource(R.string.home_today_debts),
          Modifier.testTag(HomeTags.DEBTS),
          onOpenToday,
      )
      DayRow(
          1,
          MovementKind.PAYMENT,
          state.collected,
          stringResource(R.string.home_today_collected),
          Modifier.testTag(HomeTags.COLLECTED),
          onOpenToday,
      )
    }
  }
}

/**
 * The label at the start and the amount at the end; the amount drops below when both do not fit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelAndAmount(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  FlowRow(
      modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    content()
  }
}

/** Row [index] of today's two: the Movement's sign, the word and the day's figure. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayRow(
    index: Int,
    kind: MovementKind,
    amount: Cents,
    title: String,
    modifier: Modifier,
    onOpen: (MovementKind) -> Unit,
) {
  val debt = kind == MovementKind.DEBT
  val open = stringResource(if (debt) R.string.home_open_debts else R.string.home_open_collected)
  val tone = toneColor(if (debt) BalanceTone.OWES else BalanceTone.CREDIT)
  Surface(
      onClick = { onOpen(kind) },
      shape = segmentShape(index, 2),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier =
          modifier.fillMaxWidth().semantics {
            role = Role.Button
            onClick(label = open) {
              onOpen(kind)
              true
            }
          },
  ) {
    LabelAndAmount(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            painterResource(if (debt) R.drawable.ic_sign_minus else R.drawable.ic_sign_plus),
            contentDescription = null,
            tint = tone,
            modifier = Modifier.size(24.dp),
        )
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized.bold())
      }
      MoneyText(
          amount,
          style = MaterialTheme.typography.headlineMediumEmphasized,
          color = tone,
          oneLine = true,
      )
    }
  }
}

/* ------------------------------------------------------------------ today */

@Composable
private fun TodayHeader(
    state: HomeUiState,
    onOpenYesterday: () -> Unit,
    onToggleExpanded: () -> Unit,
) {
  val quiet = state.movements.isEmpty()
  Row(
      Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        stringResource(if (quiet) R.string.home_today_none else R.string.home_today_title),
        style = MaterialTheme.typography.titleMedium.bold(),
        modifier = Modifier.weight(1f, fill = false),
    )
    when {
      quiet ->
          HeaderLink(
              stringResource(R.string.home_show_yesterday),
              HomeTags.YESTERDAY,
              onOpenYesterday,
          )
      state.movements.size > HOME_ROWS ->
          HeaderLink(
              if (state.expanded) stringResource(R.string.home_show_less)
              else stringResource(R.string.home_show_all_count, state.movements.size),
              HomeTags.SHOW_ALL,
              onToggleExpanded,
          )
    }
  }
}

@Composable
private fun HeaderLink(text: String, tag: String, onClick: () -> Unit) {
  TextButton(
      onClick = onClick,
      colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
      modifier = Modifier.testTag(tag),
  ) {
    Text(text)
  }
}

/* ------------------------------------------------------------------ empty */

/** A store with no people yet: one centred block whose only action is the first Debt. */
@Composable
private fun EmptyStart(onRecord: () -> Unit, modifier: Modifier) {
  CentredEmpty(
      line = stringResource(R.string.home_empty_card_title),
      modifier = modifier.testTag(HomeTags.EMPTY),
  ) {
    SadadButton(
        text = stringResource(R.string.home_empty_cta),
        onClick = onRecord,
        modifier = Modifier.fillMaxWidth().testTag(HomeTags.EMPTY_CTA),
    )
  }
}

/* ------------------------------------------------------------------ text */

/**
 * «إدخال واحد»، «إدخالان»، «3 إدخالات»، «11 إدخالًا» — the count picks the form, not the locale.
 */
internal fun entriesLabel(count: Int): String =
    when (count) {
      1 -> "إدخال واحد بانتظار الإرسال"
      2 -> "إدخالان بانتظار الإرسال"
      in 3..10 -> "$count إدخالات بانتظار الإرسال"
      else -> "$count إدخالًا بانتظار الإرسال"
    }

/** «الاثنين 14 ديسمبر»: weekday, day and month in Arabic with Latin digits, no year. */
internal fun dayName(day: LocalDate): String = DAY_FORMAT.format(day)

/** «8:00 م»: the time the offline window closes, in the phone's zone. */
internal fun clockTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    TIME_FORMAT.withZone(zone).format(Instant.ofEpochMilli(epochMillis))

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar-u-nu-latn"))

private val DAY_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("ar-u-nu-latn"))
