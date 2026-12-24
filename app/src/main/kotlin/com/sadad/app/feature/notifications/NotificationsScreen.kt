package com.sadad.app.feature.notifications

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.ui.LocalAppSnackbar
import com.sadad.app.ui.components.EmptyState
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.SegmentedRow
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.isolated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NotificationsScreen(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val storeUserId by
      produceState<String?>(null) {
        val graph =
            withContext(Dispatchers.IO) { (context.applicationContext as SadadApplication).graph }
        graph.accounts.state.collect { value = it.activeStoreUserId }
      }
  val reminders =
      remember(context.applicationContext) { DueReminders.get(context.applicationContext) }
  NotificationsScreen(reminders, storeUserId.orEmpty(), modifier)
}

/**
 * The Notifications board's «مواعيد الاستحقاق»: one card per reminder, unread ones marked with an
 * amber dot, read ones faded, and the footnote on when they arrive.
 */
@Composable
fun NotificationsScreen(
    reminders: DueReminders,
    storeUserId: String,
    modifier: Modifier = Modifier,
) {
  val inbox = remember(reminders, storeUserId) { reminders.inbox(storeUserId) }
  val collected by inbox.collectAsState(initial = emptyList())
  val events = collected.filter { it.storeUserId == storeUserId }
  val snackbar = LocalAppSnackbar.current
  val dismissed = stringResource(R.string.reminder_dismissed)
  val undo = stringResource(R.string.reminder_undo)
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  LaunchedEffect(storeUserId, events.map { it.id }) {
    if (storeUserId.isNotEmpty()) reminders.markAllRead(storeUserId)
  }
  LazyColumn(
      modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(SegmentedGap),
  ) {
    item(key = "head") {
      Text(
          stringResource(R.string.reminder_channel),
          color = muted,
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.semantics { heading() },
      )
    }
    if (events.isEmpty()) {
      item(key = "empty") {
        EmptyState(
            title = stringResource(R.string.reminders_empty),
            icon = R.drawable.ic_notifications,
            modifier = Modifier.fillMaxWidth(),
        )
      }
    } else {
      itemsIndexed(events, key = { _, it -> it.id }) { index, event ->
        ReminderRow(
            event = event,
            index = index,
            count = events.size,
            onDone = {
              // On the shared host: leaving the page does not lose the dismissal.
              snackbar?.show(dismissed, undo) {
                if (it != SnackbarResult.ActionPerformed) reminders.dismiss(event.id)
              }
            },
            modifier = Modifier.animateItem(),
        )
      }
    }
    item(key = "foot") {
      Text(
          stringResource(R.string.reminders_footnote),
          color = muted,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(top = 12.dp),
      )
    }
  }
}

/** One reminder as a segmented row; an unread one carries a badge dot on its bell. */
@Composable
private fun ReminderRow(
    event: Reminder,
    index: Int,
    count: Int,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
  SegmentedRow(
      index = index,
      count = count,
      headline = event.contactName,
      supporting =
          stringResource(
              if (event.stage == "today") R.string.reminder_when_today
              else R.string.reminder_when_tomorrow,
              event.dueDate,
              // Unbreakable: a wrapped line must not part the shekel from its number.
              isolated(formatShekels(event.amountCents).replace(' ', '\u00A0')),
          ),
      leading = {
        BadgedBox(badge = { if (!event.read) Badge() }) {
          Icon(painterResource(R.drawable.ic_notifications), null, Modifier.size(24.dp))
        }
      },
      // The row does this one thing, and the snackbar offers undo.
      trailing = {
        Text(
            stringResource(R.string.reminder_mark_done),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
      },
      onClick = onDone,
      modifier =
          modifier.alpha(if (event.read) 0.6f else 1f).animateContentSize().semantics {
            role = Role.Button
          },
  )
}
