package com.sadad.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.MovementCircle
import com.sadad.app.ui.components.MovementRow
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.formatTime
import com.sadad.app.ui.components.movementSign
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.app.ui.components.toneColor
import com.sadad.app.ui.theme.sadadBrand
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** The handles the screen tests and the a11y sweep hold on to. */
object HomeTags {
  const val SCREEN = "screen:home"
  const val HERO = "home:hero"
  const val DATE = "home:date"
  const val NET = "home:net"
  const val DEBTS = "home:debts"
  const val COLLECTED = "home:collected"
  const val SHOW_ALL = "home:show-all"
  const val YESTERDAY = "home:yesterday"
  const val OFFLINE = "home:offline"
  const val EMPTY_CTA = "home:empty-cta"

  fun movement(id: String) = "home:movement-$id"
}

/**
 * Today, nothing else: the date and the day's net in a green card, the day's Debts and collected
 * money in two tiles, then the day's newest Movements, opened in place to the whole day. A new
 * store sees how to start instead, and a store that cannot reach the server is told how many
 * entries wait and until when it may keep recording.
 */
@Composable
fun HomeScreen(
    onOpenContact: (String) -> Unit = {},
    onRecord: () -> Unit = {},
    onOpenYesterday: () -> Unit = {},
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
      BoxWithConstraints(Modifier.fillMaxSize()) {
        // The fold: the hero grows until the fifth row ends just above the bottom bar.
        val fold = maxHeight - PageTop - PageBottom
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = PageTop, bottom = PageBottom)
        ) {
          // Ticket 238 builds the new store's centred «سجّل أول دين» here.
          if (state.empty) {
            state.offline?.let { OfflineBanner(it) }
            EmptyStart(onRecord)
          } else {
            Today(state, fold, onOpenContact, onOpenYesterday, onToggleExpanded)
          }
        }
      }
    }
  }
}

private val PageTop = 4.dp
private val PageBottom = 8.dp
private val Gap = 16.dp
private val HeroMin = 168.dp
private val HeroMax = 280.dp

@Composable
private fun Today(
    state: HomeUiState,
    fold: Dp,
    onOpenContact: (String) -> Unit,
    onOpenYesterday: () -> Unit,
    onToggleExpanded: () -> Unit,
) {
  val rows = state.shown
  val row: @Composable (Int) -> Unit = { index ->
    val movement = rows[index]
    MovementRow(
        name = movement.name,
        kind = movement.kind,
        direction = movement.direction,
        amount = movement.amount,
        time = formatTime(movement.createdAt),
        index = index,
        count = rows.size,
        pending = movement.pending,
        onClick = { onOpenContact(movement.contactId) },
        modifier = Modifier.testTag(HomeTags.movement(movement.id)),
    )
  }
  Fold(
      height = fold,
      above = { state.offline?.let { OfflineBanner(it) } },
      hero = { Hero(state) },
      below = {
        Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
          TodayHeader(state, onOpenYesterday, onToggleExpanded)
          for (index in 0 until minOf(rows.size, HOME_ROWS)) row(index)
        }
      },
  )
  // The rest of the day, below the fold once «عرض الكل» opens it.
  if (rows.size > HOME_ROWS) {
    Column(
        Modifier.padding(top = SegmentedGap),
        verticalArrangement = Arrangement.spacedBy(SegmentedGap),
    ) {
      for (index in HOME_ROWS until rows.size) row(index)
    }
  }
}

/**
 * [above], [hero] and [below] stacked with [Gap] between, the hero sized so the three fill
 * [height]: never under [HeroMin] or over [HeroMax], and never shorter than its own content at a
 * large font.
 */
@Composable
private fun Fold(
    height: Dp,
    above: @Composable () -> Unit,
    hero: @Composable () -> Unit,
    below: @Composable () -> Unit,
) {
  Layout(contents = listOf(above, hero, below)) { (aboveParts, heroParts, belowParts), constraints
    ->
    val width = constraints.maxWidth
    val loose = Constraints(maxWidth = width)
    val top = aboveParts.map { it.measure(loose) }
    val bottom = belowParts.map { it.measure(loose) }
    val gap = Gap.roundToPx()
    val topHeight = top.sumOf { it.height + gap }
    val bottomHeight = bottom.sumOf { it.height } + gap
    val content = heroParts.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0
    val heroHeight =
        (height.roundToPx() - topHeight - bottomHeight)
            .coerceIn(HeroMin.roundToPx(), HeroMax.roundToPx())
            .coerceAtLeast(content)
    val middle = heroParts.map { it.measure(Constraints.fixed(width, heroHeight)) }
    val total = topHeight + heroHeight + bottomHeight
    layout(width, total) {
      var y = 0
      top.forEach {
        it.placeRelative(0, y)
        y += it.height + gap
      }
      middle.forEach { it.placeRelative(0, y) }
      y += heroHeight + gap
      bottom.forEach {
        it.placeRelative(0, y)
        y += it.height
      }
    }
  }
}

/* ---------------------------------------------------------------- offline */

@Composable
private fun OfflineBanner(offline: HomeOffline) {
  Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = RoundedCornerShape(12.dp),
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

@Composable
private fun Hero(state: HomeUiState) {
  val scheme = MaterialTheme.colorScheme
  Column(
      Modifier.fillMaxSize().testTag(HomeTags.HERO),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) {
      Column(
          Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
      ) {
        Text(
            dayName(state.today),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag(HomeTags.DATE),
        )
        // Not a Debt or a Payment, so no sign: how far apart the two tiles are.
        MoneyText(
            Cents(abs((state.debts - state.collected).value)),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.testTag(HomeTags.NET),
        )
      }
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      DayTile(
          MovementKind.DEBT,
          state.debts,
          stringResource(R.string.home_today_debts),
          Modifier.weight(1f).testTag(HomeTags.DEBTS),
      )
      DayTile(
          MovementKind.PAYMENT,
          state.collected,
          stringResource(R.string.home_today_collected),
          Modifier.weight(1f).testTag(HomeTags.COLLECTED),
      )
    }
  }
}

/** A customer's circle and the day's figure; [label] is spoken, never drawn. */
@Composable
private fun DayTile(kind: MovementKind, amount: Cents, label: String, modifier: Modifier) {
  Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier =
          modifier.fillMaxHeight().semantics(mergeDescendants = true) {
            contentDescription = label
          },
  ) {
    Row(
        Modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      MovementCircle(kind, movementSign(kind, Direction.RECEIVABLE))
      MoneyText(
          amount,
          style = MaterialTheme.typography.titleLarge,
          color =
              toneColor(if (kind == MovementKind.DEBT) BalanceTone.OWES else BalanceTone.CREDIT),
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
      Modifier.fillMaxWidth().padding(bottom = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        stringResource(if (quiet) R.string.home_today_none else R.string.home_today_title),
        style = MaterialTheme.typography.titleMedium,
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
  Box(
      Modifier.heightIn(min = 48.dp)
          .clip(RoundedCornerShape(12.dp))
          .clickable(role = Role.Button, onClick = onClick)
          .padding(horizontal = 8.dp)
          .testTag(tag),
      contentAlignment = Alignment.Center,
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = sadadBrand.link)
  }
}

/* ------------------------------------------------------------------ empty */

@Composable
private fun EmptyStart(onRecord: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Column(
      Modifier.fillMaxWidth().padding(top = 48.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(
        stringResource(R.string.home_empty_card_title),
        style = MaterialTheme.typography.titleLarge,
        color = scheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Box(
        Modifier.fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.primary)
            .clickable(onClick = onRecord)
            .testTag(HomeTags.EMPTY_CTA)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
      Text(
          stringResource(R.string.home_empty_cta),
          style = MaterialTheme.typography.titleMedium,
          color = scheme.onPrimary,
      )
    }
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
