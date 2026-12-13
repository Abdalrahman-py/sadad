package com.sadad.app.feature.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.data.ledger.WhatsAppPhone
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.BalanceWord
import com.sadad.app.ui.components.HERO_FIGURE_TAG
import com.sadad.app.ui.components.HERO_LINE_TAG
import com.sadad.app.ui.components.HeroBox
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.SegmentedRow
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.app.ui.theme.sadadBrand
import com.sadad.ledger.Cents
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The handles the screen tests and the a11y sweep hold on to. */
object HomeTags {
  const val SCREEN = "screen:home"
  const val OWED = HERO_FIGURE_TAG
  const val OWES = HERO_LINE_TAG
  const val MONTH_LINE = "home:month"
  const val FOLLOW = "home:follow"
  const val SHOW_ALL = "home:show-all"
  const val OFFLINE = "home:offline"
  const val EMPTY_CTA = "home:empty-cta"

  fun follow(contactId: String) = "home:follow-$contactId"

  fun remind(contactId: String) = "home:remind-$contactId"
}

/**
 * Two questions, nothing else: what people owe the store and what the store owes, then who is late
 * enough to chase. A new store sees how to start instead, and a store that cannot reach the server
 * is told how many entries wait and until when it may keep recording.
 */
@Composable
fun HomeScreen(
    onOpenContact: (String) -> Unit = {},
    onOpenPeople: (filter: String?) -> Unit = {},
    onRecord: () -> Unit = {},
    onOpenMonth: (YearMonth) -> Unit = {},
    viewModel: HomeViewModel = homeViewModel(),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(viewModel, lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.followMonth() }
  }
  HomeContent(
      state = state,
      onOpenContact = onOpenContact,
      onOpenPeople = onOpenPeople,
      onRecord = onRecord,
      onOpenMonth = onOpenMonth,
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
    onOpenPeople: (filter: String?) -> Unit = {},
    onRecord: () -> Unit = {},
    onOpenMonth: (YearMonth) -> Unit = {},
    onRefresh: () -> Unit = {},
) {
  val storeName = state.storeName.ifBlank { stringResource(R.string.home_default_store) }
  Column(Modifier.fillMaxSize().sadadPageBackground().testTag(HomeTags.SCREEN)) {
    if (!state.loaded) {
      val loading = stringResource(R.string.home_loading)
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.semantics { contentDescription = loading })
      }
      return@Column
    }
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh) {
      Column(
          Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        val offline = state.offline
        if (offline != null) OfflineBanner(offline)
        if (state.empty) {
          EmptyStart(onRecord)
        } else {
          Hero(state)
          MonthCard(state, onOpenMonth)
          FollowUpSection(
              followUps = state.followUps,
              count = state.followUpCount,
              storeName = storeName,
              onOpenContact = onOpenContact,
              onOpenPeople = onOpenPeople,
          )
        }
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
  HeroBox(
      label = stringResource(R.string.home_owed_to_store),
      figure = formatShekels(state.owedToStore),
      line = stringResource(R.string.home_store_owes_line, formatShekels(state.storeOwes)),
  )
}

/* ------------------------------------------------------------------ month */

@Composable
private fun MonthCard(state: HomeUiState, onOpenMonth: (YearMonth) -> Unit) {
  Card(
      onClick = { onOpenMonth(state.month) },
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      modifier = Modifier.fillMaxWidth().testTag(HomeTags.MONTH_LINE),
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(monthName(state.month), style = MaterialTheme.typography.titleMedium)
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        MonthFigure(
            stringResource(R.string.home_month_debts),
            state.monthDebts,
            Modifier.weight(1f),
        )
        MonthFigure(
            stringResource(R.string.home_month_collection),
            state.monthPayments,
            Modifier.weight(1f),
            paymentsLabel(state.monthPaymentsCount),
        )
        Icon(
            painterResource(R.drawable.ic_chevron_start),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun MonthFigure(label: String, cents: Cents, modifier: Modifier, count: String? = null) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    MoneyText(cents, style = MaterialTheme.typography.titleLarge)
    if (count != null) {
      Text(
          count,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/* -------------------------------------------------------------- follow-up */

@Composable
private fun FollowUpSection(
    followUps: List<HomeFollowUp>,
    count: Int,
    storeName: String,
    onOpenContact: (String) -> Unit,
    onOpenPeople: (filter: String?) -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val brand = sadadBrand
  val context = LocalContext.current
  val link = brand.link
  Column(
      Modifier.fillMaxWidth().testTag(HomeTags.FOLLOW),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
            stringResource(R.string.home_follow_title),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        if (count > 0) {
          Surface(color = brand.owesSoft, shape = RoundedCornerShape(12.dp)) {
            Box(
                Modifier.heightIn(min = 24.dp)
                    .widthIn(min = 24.dp)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
              Text("$count", style = MaterialTheme.typography.bodySmall, color = brand.owes)
            }
          }
        }
      }
      Box(
          Modifier.heightIn(min = 44.dp)
              .clickable { onOpenPeople("late") }
              .testTag(HomeTags.SHOW_ALL)
              .semantics { role = Role.Button },
          contentAlignment = Alignment.CenterEnd,
      ) {
        Text(
            stringResource(R.string.home_show_all),
            style = MaterialTheme.typography.labelLarge,
            color = link,
        )
      }
    }
    if (followUps.isEmpty()) {
      Text(
          stringResource(R.string.home_follow_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
      followUps.forEachIndexed { index, person ->
        FollowUpRow(
            index = index,
            count = followUps.size,
            person = person,
            onOpenContact = onOpenContact,
            onRemind = { openWhatsApp(context, person, storeName) },
        )
      }
    }
    Text(
        stringResource(R.string.home_remind_note),
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = scheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun FollowUpRow(
    index: Int,
    count: Int,
    person: HomeFollowUp,
    onOpenContact: (String) -> Unit,
    onRemind: () -> Unit,
) {
  val remindLabel = reminderLabel(person.name)
  SegmentedRow(
      index = index,
      count = count,
      headline = person.name,
      leading = { Text(initialsOf(person.name), style = MaterialTheme.typography.titleMedium) },
      supporting =
          person.lateDays?.let { lateLabel(it) } ?: stringResource(R.string.home_follow_today),
      trailing = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BalanceWord(person.amount.value)
          IconButton(
              onClick = onRemind,
              modifier =
                  Modifier.testTag(HomeTags.remind(person.contactId)).semantics {
                    contentDescription = remindLabel
                  },
          ) {
            Icon(painterResource(R.drawable.ic_whatsapp), contentDescription = null)
          }
        }
      },
      onClick = { onOpenContact(person.contactId) },
      modifier = Modifier.testTag(HomeTags.follow(person.contactId)),
  )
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

/** «دفعة واحدة»، «دفعتان»، «14 دفعة». */
internal fun paymentsLabel(count: Int): String =
    when (count) {
      1 -> "دفعة واحدة"
      2 -> "دفعتان"
      in 3..10 -> "$count دفعات"
      else -> "$count دفعة"
    }

/** «متأخر يوم واحد»، «متأخر يومين»، «متأخر 3 أيام»، «متأخر 15 يومًا». */
@Composable
private fun lateLabel(days: Int): String =
    when (days) {
      1 -> stringResource(R.string.home_late_one)
      2 -> stringResource(R.string.home_late_two)
      in 3..10 -> stringResource(R.string.home_late_few, days)
      else -> stringResource(R.string.home_late_many, days)
    }

@Composable
private fun reminderLabel(name: String): String = stringResource(R.string.home_remind, name)

/** «أكتوبر»: fixed Arabic names, the same as the statement's, whatever the phone's Arabic. */
internal fun monthName(month: YearMonth): String =
    month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ar"))

/** «8:00 م»: the time the offline window closes, in the phone's zone. */
internal fun clockTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    TIME_FORMAT.withZone(zone).format(Instant.ofEpochMilli(epochMillis))

internal fun openWhatsApp(context: Context, person: HomeFollowUp, storeName: String) {
  val parsed = WhatsAppPhone.parse(person.phone)
  if (parsed == null) {
    Toast.makeText(context, R.string.home_remind_invalid_phone, Toast.LENGTH_LONG).show()
    return
  }
  val number =
      WhatsAppPhone.waNumber(
          parsed.phone,
          parsed.code ?: person.whatsappCode,
      )
  val body =
      "مرحبًا ${person.name}، معك $storeName. تذكير ودّي: عليك ${formatShekels(person.amount)}."
  runCatching {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(body)}"))
    )
  }
}

private fun initialsOf(name: String): String {
  val words = name.trim().split(' ').filter { it.isNotEmpty() }
  return when {
    words.size > 1 -> "${words[0].first()}${words[1].first()}"
    words.size == 1 -> words[0].take(2)
    else -> "؟"
  }
}

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar-u-nu-latn"))
