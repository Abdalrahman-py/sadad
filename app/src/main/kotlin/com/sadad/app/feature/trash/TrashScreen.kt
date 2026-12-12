package com.sadad.app.feature.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.feature.notifications.DueReminders
import com.sadad.app.requireGraph
import com.sadad.app.ui.ShowSnackbar
import com.sadad.app.ui.components.ConfirmDialog
import com.sadad.app.ui.components.EmptyState
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.SegmentedRow
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.nameInitials

@Composable
fun TrashScreen() {
  TrashScreen(trashViewModel())
}

/**
 * The Trash board: the intro, one card per archived item with «استعادة»; messages go to the shared
 * snackbar.
 */
@Composable
fun TrashScreen(viewModel: TrashViewModel, modifier: Modifier = Modifier) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  // The message stays in the state after it is shown: the same text again does not show twice.
  ShowSnackbar(state.message)

  Box(modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentedGap),
    ) {
      item(key = "intro") {
        Text(
            stringResource(R.string.trash_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
      }
      if (state.items.isEmpty()) {
        item(key = "empty") {
          EmptyState(
              title = stringResource(R.string.trash_empty_title),
              detail = stringResource(R.string.trash_empty_detail),
              icon = R.drawable.ic_archive,
              modifier = Modifier.fillMaxWidth(),
          )
        }
      } else {
        itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
          TrashRow(
              item,
              index = index,
              count = state.items.size,
              restoring = item.id in state.restoring,
              onRestore = { viewModel.restore(item) },
              onDelete = { viewModel.askDelete(item) },
              modifier = Modifier.animateItem(),
          )
        }
      }
    }
  }

  state.confirm?.let { item ->
    ConfirmDialog(
        title = stringResource(R.string.trash_confirm_title),
        message = stringResource(R.string.trash_confirm_message),
        confirmText = stringResource(R.string.trash_confirm_delete),
        dismissText = stringResource(R.string.trash_cancel),
        onConfirm = { viewModel.deleteForGood(item) },
        onDismiss = viewModel::dismissDelete,
        destructive = true,
    )
  }
}

/** One archived item as a segmented row: «استعادة» and the destructive «حذف» at its end. */
@Composable
private fun TrashRow(
    item: TrashItem,
    index: Int,
    count: Int,
    restoring: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val title = item.title()
  SegmentedRow(
      index = index,
      count = count,
      headline = title,
      supporting = item.detail(),
      leading = { Text(nameInitials(title), style = MaterialTheme.typography.titleMedium) },
      trailing = {
        Row {
          TextButton(onClick = onRestore, enabled = !restoring) {
            Text(stringResource(R.string.trash_restore))
          }
          TextButton(
              onClick = onDelete,
              enabled = !restoring,
              colors =
                  ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) {
            Text(stringResource(R.string.trash_delete))
          }
        }
      },
      modifier = modifier,
  )
}

@Composable
private fun TrashItem.title(): String =
    when (this) {
      is TrashItem.Contact -> contact.name
      is TrashItem.Notification -> reminder.contactName
    }

@Composable
private fun TrashItem.detail(): String =
    when (this) {
      is TrashItem.Contact ->
          stringResource(R.string.trash_kind_contact) +
              if (contact.phone.isBlank()) "" else " · ${contact.phone}"
      is TrashItem.Notification ->
          stringResource(R.string.trash_kind_notification) +
              " · ${formatCents(reminder.amountCents)} · ${reminder.dueDate}"
    }

@Composable
private fun trashViewModel(): TrashViewModel {
  val graph = requireGraph()
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              val app = this[APPLICATION_KEY] as SadadApplication
              val store = checkNotNull(graph.current.value) { "the trash needs an open store" }
              val storeUserId = store.account.storeUserId
              TrashViewModel(
                  store.repository,
                  store.personLedger.archivedContacts(),
                  store.outbox,
                  DueReminders.get(app),
                  TrashHidden.get(app, storeUserId),
                  storeUserId,
                  app,
              )
            }
          }
  )
}
