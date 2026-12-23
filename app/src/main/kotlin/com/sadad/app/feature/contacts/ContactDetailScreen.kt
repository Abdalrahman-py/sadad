package com.sadad.app.feature.contacts

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.requireGraph
import com.sadad.app.ui.LocalAppSnackbar
import com.sadad.app.ui.ShowSnackbar
import com.sadad.app.ui.TopBarActions
import com.sadad.app.ui.components.ConfirmDialog
import com.sadad.app.ui.components.EmptyState
import com.sadad.app.ui.components.HeroBox
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.MovementRow
import com.sadad.app.ui.components.PersonAvatar
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SadadButtonStyle
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.StickyActions
import com.sadad.app.ui.components.balanceSign
import com.sadad.app.ui.components.formatAmount
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.formatSignedAmount
import com.sadad.app.ui.components.formatTime
import com.sadad.app.ui.components.spokenAmount
import com.sadad.app.ui.components.toneColor
import com.sadad.app.ui.theme.SETTLED_ALPHA
import com.sadad.ledger.Cents
import com.sadad.ledger.PaymentMethod
import java.time.YearMonth
import kotlinx.coroutines.launch

internal object ContactsTag {
  const val TITLE = "contact:title"
  const val MOVEMENTS = "contact:movements"
  const val SETTLED = "contact:settled"
  const val MENU = "contact:menu"
}

@Composable
fun ContactDetailScreen(
    contactId: String,
    onBack: () -> Unit,
    onRecord: (contactId: String, payment: Boolean) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val viewModel = contactDetailViewModel(contactId)
  ContactDetailScreen(
      viewModel,
      onBack,
      { onRecord(contactId, false) },
      { onRecord(contactId, true) },
      onEdit,
      modifier,
  )
}

/**
 * The Contact board: who they are and where they stand, then every entry with the balance after it,
 * and the two sticky buttons that record for this person. Call and WhatsApp are labelled buttons;
 * edit, the statement and archive sit in the ⋯ menu.
 */
@Composable
internal fun ContactDetailScreen(
    viewModel: ContactDetailViewModel,
    onBack: () -> Unit,
    onRecordDebt: () -> Unit,
    onRecordPayment: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsState()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  LaunchedEffect(state.done) { if (state.done) onBack() }
  ShowSnackbar(state.error, onShown = viewModel::clearError)
  UndoSnackbar(
      state.undoName?.let { stringResource(R.string.contacts_delete_undo, it) },
      viewModel::undoDelete,
  )
  UndoSnackbar(
      state.undoMovement?.let {
        stringResource(
            if (it == MovementKind.DEBT) R.string.contacts_deleted_debt
            else R.string.contacts_deleted_payment
        )
      },
      viewModel::undoMovementDelete,
  )
  fun openWhatsApp(number: String) {
    try {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number")))
      // Armed only after a successful launch: a failed one must not bypass the PIN.
      AppLock.get(context).skipNextLock()
    } catch (_: ActivityNotFoundException) {
      viewModel.reportError(context.getString(R.string.contacts_whatsapp_missing))
    }
  }
  val onWhatsApp: () -> Unit = { viewModel.remind()?.let(::openWhatsApp) }
  val onCall: () -> Unit = {
    try {
      context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${state.phone}")))
      // As for WhatsApp: armed only after the dialer opened.
      AppLock.get(context).skipNextLock()
    } catch (_: ActivityNotFoundException) {
      viewModel.reportError(context.getString(R.string.contacts_call_missing))
    }
  }
  val onShare: () -> Unit = { scope.launch { viewModel.share(context) } }
  // A supplier is whoever the store owes or has paid out to; the labels follow that side.
  val supplier = state.isSupplier
  val net = state.balance.value - state.payable.value
  // Plain remember: closed again on every visit (ticket 428).
  var settledOpen by remember { mutableStateOf(false) }
  val motion = MaterialTheme.motionScheme
  val fade = motion.defaultEffectsSpec<Float>()
  val placement = motion.defaultSpatialSpec<IntOffset>()
  val settledDescription = stringResource(R.string.contacts_row_is_settled)
  val viewConfiguration = LocalViewConfiguration.current
  val movementPressConfiguration =
      remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
          override val longPressTimeoutMillis = 2_000L
        }
      }

  Column(modifier.fillMaxSize()) {
    ContactBarActions(
        state = state,
        onEdit = onEdit,
        onShare = onShare,
        onCode = viewModel::askCode,
        onArchive = viewModel::requestDelete,
    )
    Box(Modifier.weight(1f)) {
      // Nothing until it has loaded: no zero balance, no «no movements» for someone who has some.
      if (state.loaded) {
        LazyColumn(
            Modifier.fillMaxSize().testTag(ContactsTag.MOVEMENTS),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
          item(key = "identity") { Identity(state, supplier) }
          if (state.syncFailure != null) {
            item(key = "sync-failure") {
              Column(
                  Modifier.fillMaxWidth().padding(vertical = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                    stringResource(R.string.contacts_saved_draft),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.contacts_sync_failed, state.syncFailure.orEmpty()),
                    color = MaterialTheme.colorScheme.error,
                )
                Text(stringResource(R.string.contacts_draft_kept))
                SadadButton(
                    text = stringResource(R.string.contacts_discard_draft),
                    style = SadadButtonStyle.SURFACE,
                    onClick = viewModel::askDiscard,
                    modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            items(state.savedDebts.size) { index ->
              val debt = state.savedDebts[index]
              Column(
                  Modifier.fillMaxWidth().padding(vertical = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                    stringResource(R.string.contacts_saved_debt),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(formatCents(debt.amountCents), color = MaterialTheme.colorScheme.error)
                debt.note?.let { Text(it) }
                debt.dueDate?.let { Text(it) }
              }
            }
          } else if (!state.missing) {
            item(key = "balance") { Hero(net, supplier) }
            item(key = "reach") {
              ReachButtons(
                  hasPhone = state.phone.isNotBlank(),
                  onCall = onCall,
                  onWhatsApp = onWhatsApp,
              )
            }
            // The newest month shares the heading's line.
            val newest = state.timeline.firstOrNull() as? ContactTimelineRow.Month
            item(key = "timeline-head") { TimelineHead(newest?.month) }
            if (state.timeline.isEmpty()) {
              item(key = "empty") {
                if (state.settledCount == 0) {
                  EmptyState(
                      title = stringResource(R.string.contacts_no_movements),
                      detail = stringResource(R.string.contacts_no_movements_detail),
                      modifier = Modifier.fillMaxWidth(),
                  )
                } else {
                  Text(
                      stringResource(R.string.contacts_nothing_open),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      style = MaterialTheme.typography.bodyMedium,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                  )
                }
              }
            }
            timelineItems(
                state.timeline.drop(if (newest == null) 0 else 1),
                keyPrefix = "",
            ) { movement, after, index, count ->
              CompositionLocalProvider(LocalViewConfiguration provides movementPressConfiguration) {
                ContactMovementRow(
                    movement,
                    after,
                    index = index,
                    count = count,
                    onDelete = { viewModel.askDeleteMovement(movement.id) },
                )
              }
            }
            if (state.settledCount > 0) {
              item(key = "settled-head") {
                SettledHead(state.settledCount, settledOpen) { settledOpen = !settledOpen }
              }
            }
            if (settledOpen) {
              // Still lazy: a long history is why the section folds.
              timelineItems(
                  state.settledTimeline,
                  keyPrefix = "settled-",
                  itemModifier = {
                    Modifier.animateItem(fade, placement, fade).alpha(SETTLED_ALPHA)
                  },
              ) { movement, after, index, count ->
                CompositionLocalProvider(
                    LocalViewConfiguration provides movementPressConfiguration
                ) {
                  ContactMovementRow(
                      movement,
                      after,
                      index = index,
                      count = count,
                      onDelete = { viewModel.askDeleteMovement(movement.id) },
                      modifier =
                          Modifier.semantics(mergeDescendants = true) {
                            stateDescription = settledDescription
                          },
                  )
                }
              }
            }
          }
        }
      }
    }
    if (!state.missing && state.loaded && state.syncFailure == null) {
      RecordActions(
          supplier = supplier,
          canPay = state.canRegisterPayments,
          onRecordDebt = onRecordDebt,
          onRecordPayment = onRecordPayment,
      )
    }
  }
  state.settleFirst?.let { amount ->
    AlertDialog(
        onDismissRequest = viewModel::dismissSettleFirst,
        title = { Text(stringResource(R.string.contacts_settle_title)) },
        text = { Text(stringResource(R.string.contacts_settle_message, formatCents(amount))) },
        confirmButton = {
          if (state.balance > Cents.ZERO && state.canRegisterPayments) {
            TextButton(
                onClick = {
                  viewModel.dismissSettleFirst()
                  onRecordPayment()
                }
            ) {
              Text(stringResource(R.string.contacts_record_payment))
            }
          }
        },
        dismissButton = {
          TextButton(onClick = viewModel::dismissSettleFirst) {
            Text(stringResource(R.string.contacts_close))
          }
        },
    )
  }
  if (state.codeQuestion != null) {
    CodeDialog(
        current = state.whatsappCode,
        onPick = { code -> scope.launch { viewModel.chooseCode(code)?.let(::openWhatsApp) } },
        onDismiss = viewModel::dismissCode,
    )
  }
  if (state.confirmDiscard) {
    ConfirmDialog(
        title = stringResource(R.string.contacts_discard_draft_title),
        message = stringResource(R.string.contacts_discard_draft_message),
        confirmText = stringResource(R.string.contacts_discard_draft),
        dismissText = stringResource(R.string.contacts_cancel),
        onConfirm = viewModel::confirmDiscard,
        onDismiss = viewModel::dismissDiscard,
        destructive = true,
    )
  }
  state.deleting?.let { movement ->
    ConfirmDialog(
        title =
            stringResource(
                if (movement.kind == MovementKind.DEBT) R.string.contacts_delete_debt_title
                else R.string.contacts_delete_payment_title
            ),
        message =
            stringResource(
                R.string.contacts_delete_entry_message,
                formatCents(movement.amount),
                ContactBalance(net).sentence,
                ContactBalance(state.netAfterDeleting(movement)).sentence,
            ),
        confirmText = stringResource(R.string.contacts_delete),
        dismissText = stringResource(R.string.contacts_cancel),
        onConfirm = viewModel::confirmDeleteMovement,
        onDismiss = viewModel::dismissDeleteMovement,
        destructive = true,
    )
  }
  if (state.confirmDelete) {
    ConfirmDialog(
        title = stringResource(R.string.contacts_confirm_delete_title),
        message = stringResource(R.string.contacts_confirm_delete_message),
        confirmText = stringResource(R.string.contacts_delete),
        dismissText = stringResource(R.string.contacts_cancel),
        onConfirm = viewModel::confirmDelete,
        onDismiss = viewModel::dismissConfirm,
        destructive = true,
    )
  }
}

/** ⋯ «خيارات أخرى» (edit, the statement and archive) in the shell's bar; the bar owns back. */
@Composable
internal fun ContactBarActions(
    state: ContactDetailState,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onCode: () -> Unit,
    onArchive: () -> Unit,
) {
  var open by rememberSaveable { mutableStateOf(false) }
  // As snapshot state: see [TopBarActions].
  val current by rememberUpdatedState(state)
  TopBarActions {
    if (current.missing || !current.loaded || current.syncFailure != null) return@TopBarActions
    Box {
      IconButton(onClick = { open = true }, modifier = Modifier.testTag(ContactsTag.MENU)) {
        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.contacts_more))
      }
      DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.contacts_edit)) },
            onClick = {
              open = false
              onEdit()
            },
        )
        DropdownMenuItem(
            text = {
              // The popup lays it out left to right otherwise, which puts «PDF» first.
              Text(
                  stringResource(R.string.contacts_share),
                  style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
              )
            },
            leadingIcon = { Icon(painterResource(R.drawable.ic_share), null) },
            onClick = {
              open = false
              onShare()
            },
        )
        DropdownMenuItem(
            text = {
              // As for the statement item: the popup would lay it out left to right.
              Text(
                  stringResource(R.string.contacts_code, current.whatsappCode),
                  style = LocalTextStyle.current.copy(textDirection = TextDirection.Rtl),
              )
            },
            leadingIcon = { Icon(painterResource(R.drawable.ic_whatsapp), null) },
            onClick = {
              open = false
              onCode()
            },
        )
        if (current.canDeleteContacts) {
          val error = MaterialTheme.colorScheme.error
          DropdownMenuItem(
              text = { Text(stringResource(R.string.contacts_delete)) },
              leadingIcon = { Icon(painterResource(R.drawable.ic_archive), null) },
              onClick = {
                open = false
                onArchive()
              },
              colors = MenuDefaults.itemColors(textColor = error, leadingIconColor = error),
          )
        }
      }
    }
  }
}

/** The two codes the server accepts, with the current one marked. */
@Composable
private fun CodeDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.contacts_code_title)) },
      text = {
        Column(Modifier.selectableGroup()) {
          for ((code, label) in
              listOf(
                  "970" to R.string.contactform_prefix_970,
                  "972" to R.string.contactform_prefix_972,
              )) {
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(selected = code == current, role = Role.RadioButton) {
                      onPick(code)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              RadioButton(selected = code == current, onClick = null)
              Text(stringResource(label))
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.contacts_cancel)) }
      },
  )
}

/** «اتصال», only with a phone, and «تذكير واتساب», as one row under the balance. */
@Composable
private fun ReachButtons(hasPhone: Boolean, onCall: () -> Unit, onWhatsApp: () -> Unit) {
  Row(
      Modifier.fillMaxWidth().padding(vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (hasPhone) {
      ReachButton(R.string.contacts_call, R.drawable.ic_phone, onCall, Modifier.weight(1f))
    }
    ReachButton(R.string.contacts_whatsapp, R.drawable.ic_whatsapp, onWhatsApp, Modifier.weight(1f))
  }
}

/** A quiet fill with full-strength text: readable without competing with «دين جديد». */
@Composable
private fun ReachButton(label: Int, icon: Int, onClick: () -> Unit, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  FilledTonalButton(
      onClick = onClick,
      modifier = modifier.defaultMinSize(minHeight = 52.dp),
      colors =
          ButtonDefaults.filledTonalButtonColors(
              containerColor = scheme.surfaceContainerHighest,
              contentColor = scheme.onSurface,
          ),
  ) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
  }
}

/** The person icon (squared for a supplier), the name, and only what is known about them. */
@Composable
private fun Identity(state: ContactDetailState, supplier: Boolean) {
  val scheme = MaterialTheme.colorScheme
  if (state.missing) {
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          stringResource(R.string.contacts_missing),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.testTag(ContactsTag.TITLE),
      )
      Text(
          stringResource(R.string.contacts_missing_detail),
          color = scheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
    }
    return
  }
  Row(
      Modifier.fillMaxWidth().padding(bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    PersonAvatar(supplier)
    Column(Modifier.weight(1f)) {
      Text(
          state.name,
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.testTag(ContactsTag.TITLE).semantics { heading() },
      )
      if (state.phone.isNotBlank()) {
        Text(
            state.phone,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
        )
      }
      if (supplier) {
        Text(
            stringResource(R.string.contacts_type_supplier),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
      if (state.note.isNotBlank()) {
        Text(
            state.note,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/**
 * A balance in the Contact page's words: owed to the store is «دين» with no sign, held for them
 * «رصيد» with «+», zero «مسدد».
 */
private class ContactBalance(net: Long) {
  val word =
      when {
        net > 0 -> "دين"
        net < 0 -> "رصيد"
        else -> "مسدد"
      }
  val tone = balanceSign(net).tone
  /** Null when settled. */
  val amount =
      when {
        net > 0 -> formatShekels(Cents(net))
        net < 0 -> formatSignedAmount(Cents(-net))
        else -> null
      }
  val spoken = (if (net < 0) "+" else "") + "${spokenAmount(Cents(net))} شيكل"
  /** The word and its amount, as the delete dialog says it. */
  val sentence = if (amount == null) word else "$word $spoken"
}

/** The shared hero box, neutral with a coloured figure, and why a supplier's balance is theirs. */
@Composable
private fun Hero(net: Long, supplier: Boolean) {
  val balance = ContactBalance(net)
  HeroBox(
      label = balance.word,
      figure = balance.amount ?: formatShekels(Cents.ZERO),
      line = if (supplier && net < 0) stringResource(R.string.contacts_supplier_explain) else null,
      figureColor = toneColor(balance.tone),
  )
}

@Composable
private fun TimelineHead(month: YearMonth?) {
  Row(
      Modifier.fillMaxWidth().padding(vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        stringResource(R.string.contacts_movements_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
    )
    if (month != null) {
      Text(
          monthTitle(month),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.padding(end = 16.dp).alignByBaseline().semantics { heading() },
      )
    }
  }
}

private fun monthTitle(month: YearMonth) = "${MONTHS[month.monthValue - 1]} ${month.year}"

@Composable
private fun MonthHeader(month: YearMonth) {
  Text(
      monthTitle(month),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.titleSmall,
      modifier =
          Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).semantics {
            heading()
          },
  )
}

/**
 * Month headers and their segmented groups. [keyPrefix] keeps a month that shows in both the open
 * and the settled list from repeating a key.
 */
private fun LazyListScope.timelineItems(
    rows: List<ContactTimelineRow>,
    keyPrefix: String,
    itemModifier: LazyItemScope.() -> Modifier = { Modifier },
    movementRow: @Composable (ContactMovement, balanceAfter: Long, index: Int, count: Int) -> Unit,
) {
  val positions = segmentPositions(rows)
  items(
      rows,
      key = { row ->
        when (row) {
          is ContactTimelineRow.Month -> "${keyPrefix}month:${row.month}"
          is ContactTimelineRow.Movement -> row.movement.id
        }
      },
      contentType = { row ->
        when (row) {
          is ContactTimelineRow.Month -> "month"
          is ContactTimelineRow.Movement -> "movement"
        }
      },
  ) { row ->
    Box(itemModifier()) {
      when (row) {
        is ContactTimelineRow.Month -> MonthHeader(row.month)
        is ContactTimelineRow.Movement -> {
          val (index, count) = positions.getValue(row.movement.id)
          movementRow(row.movement, row.balanceAfter, index, count)
        }
      }
    }
  }
}

/** «المسددة (N)» and its arrow: opens and closes the settled rows. */
@Composable
private fun SettledHead(count: Int, open: Boolean, onToggle: () -> Unit) {
  val state =
      stringResource(if (open) R.string.contacts_settled_open else R.string.contacts_settled_closed)
  val turn by
      animateFloatAsState(
          if (open) 180f else 0f,
          MaterialTheme.motionScheme.defaultSpatialSpec(),
          label = "settled-arrow",
      )
  TextButton(
      onClick = onToggle,
      modifier =
          Modifier.fillMaxWidth()
              .padding(top = 8.dp)
              .heightIn(min = 48.dp)
              .testTag(ContactsTag.SETTLED)
              .semantics { stateDescription = state },
  ) {
    Text(
        stringResource(R.string.contacts_settled_count, count),
        style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.width(8.dp))
    Icon(
        painterResource(R.drawable.ic_chevron_down_wide),
        contentDescription = null,
        modifier = Modifier.size(24.dp).rotate(turn),
    )
  }
}

/** Row [index] and the row count of its month's segmented group, by movement id. */
private fun segmentPositions(rows: List<ContactTimelineRow>): Map<String, Pair<Int, Int>> {
  val positions = HashMap<String, Pair<Int, Int>>()
  val group = mutableListOf<String>()
  fun close() {
    group.forEachIndexed { index, id -> positions[id] = index to group.size }
    group.clear()
  }
  rows.forEach { row ->
    when (row) {
      is ContactTimelineRow.Month -> close()
      is ContactTimelineRow.Movement -> group += row.movement.id
    }
  }
  close()
  return positions
}

/**
 * One entry as row [index] of [count] in its month: the shared Movement row with the note (or the
 * type word) as its title, the time, the amount, and the balance it left behind. A two-second hold
 * offers the delete; a refused one says why when tried.
 */
@Composable
private fun ContactMovementRow(
    movement: ContactMovement,
    afterNet: Long,
    index: Int,
    count: Int,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var showDelete by rememberSaveable(movement.id) { mutableStateOf(false) }
  val deleteLabel =
      stringResource(
          if (movement.kind == MovementKind.DEBT) R.string.contacts_delete_debt_action
          else R.string.contacts_delete_payment_action
      )
  val scheme = MaterialTheme.colorScheme
  val after = ContactBalance(afterNet)
  val title =
      movement.note.ifBlank {
        stringResource(
            if (movement.kind == MovementKind.DEBT) R.string.quickadd_note_none
            else R.string.contacts_kind_payment
        )
      }
  val method = movement.method?.takeIf { movement.note.isBlank() }?.let { methodLabel(it) }
  val offersDelete = movement.canDelete || movement.blockedReason != null
  MovementRow(
      name = title,
      modifier = modifier,
      kind = movement.kind,
      amount = movement.amount,
      time = formatTime(movement.createdAt),
      index = index,
      count = count,
      pending = movement.pending,
      supportingExtra = {
        Column {
          method?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
          movement.settled?.let { settled ->
            Text(
                stringResource(
                    R.string.contacts_row_settled_credit,
                    formatCents(settled),
                    formatCents(movement.credit ?: Cents.ZERO),
                ),
                color = scheme.tertiary,
                style = MaterialTheme.typography.bodySmall,
            )
          }
          movement.left?.let { left ->
            Text(
                stringResource(
                    R.string.contacts_row_left,
                    formatAmount(left),
                    formatAmount(movement.amount),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
          }
          movement.offsetted?.let { used ->
            Text(
                stringResource(R.string.contacts_row_offset, formatCents(used)),
                color = scheme.tertiary,
                style = MaterialTheme.typography.bodySmall,
            )
          }
          when {
            movement.deletePending ->
                Text(
                    stringResource(R.string.contacts_delete_entry_pending),
                    style = MaterialTheme.typography.bodySmall,
                )
            offersDelete && showDelete ->
                TextButton(
                    onClick = {
                      showDelete = false
                      onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                ) {
                  Text(deleteLabel)
                }
          }
        }
      },
      trailingBelow =
          if (movement.pending) null
          else {
            {
              // The word first, so on the Arabic page it sits to the right of its figure.
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    after.word,
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.alignByBaseline(),
                )
                after.amount?.let { figure ->
                  // Left to right, or the Arabic page reorders ₪, the sign and the digits.
                  MoneyText(
                      figure,
                      color = toneColor(after.tone),
                      style = MaterialTheme.typography.titleSmall,
                      modifier =
                          Modifier.alignByBaseline().semantics {
                            contentDescription = after.spoken
                          },
                  )
                }
              }
            }
          },
      onClick = if (offersDelete) ({ showDelete = false }) else null,
      onLongClick = if (offersDelete) ({ showDelete = true }) else null,
      onLongClickLabel = deleteLabel.takeIf { offersDelete },
  )
}

/**
 * «دين» filled and «دفعة» tonal in one connected button group; labels follow the side, and a locked
 * payment says who can unlock it.
 */
@Composable
private fun RecordActions(
    supplier: Boolean,
    canPay: Boolean,
    onRecordDebt: () -> Unit,
    onRecordPayment: () -> Unit,
) {
  val debtLabel =
      stringResource(
          if (supplier) R.string.contacts_record_goods else R.string.contacts_record_debt
      )
  val payLabel =
      stringResource(
          if (supplier) R.string.contacts_pay_supplier else R.string.contacts_record_payment
      )
  StickyActions {
    ButtonGroup(
        // Two weighted buttons always fit (ContactA11yTest checks the largest font), and the stock
        // indicator is composed off screen as a 16dp unlabelled button.
        overflowIndicator = {},
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
      customItem(
          buttonGroupContent = {
            Button(
                onClick = onRecordDebt,
                shapes =
                    if (canPay)
                        ButtonDefaults.shapes(
                            ButtonGroupDefaults.connectedLeadingButtonShape,
                            ButtonGroupDefaults.connectedLeadingButtonPressShape,
                        )
                    else ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) {
              Icon(painterResource(R.drawable.ic_payment_out), null)
              Spacer(Modifier.width(ButtonDefaults.IconSpacing))
              Text(debtLabel)
            }
          },
          menuContent = { DropdownMenuItem(text = { Text(debtLabel) }, onClick = onRecordDebt) },
      )
      if (canPay) {
        customItem(
            buttonGroupContent = {
              FilledTonalButton(
                  onClick = onRecordPayment,
                  shapes =
                      ButtonDefaults.shapes(
                          ButtonGroupDefaults.connectedTrailingButtonShape,
                          ButtonGroupDefaults.connectedTrailingButtonPressShape,
                      ),
                  modifier = Modifier.weight(1f).heightIn(min = 56.dp),
              ) {
                Icon(painterResource(R.drawable.ic_payment_in), null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(payLabel)
              }
            },
            menuContent = {
              DropdownMenuItem(text = { Text(payLabel) }, onClick = onRecordPayment)
            },
        )
      }
    }
    if (!canPay) {
      Row(
          Modifier.weight(1f)
              .heightIn(min = 56.dp)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
              .padding(horizontal = 16.dp, vertical = 8.dp)
              .semantics(mergeDescendants = true) {},
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
            painterResource(R.drawable.ic_lock),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.contacts_payments_restricted),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

private val MONTHS =
    listOf(
        "يناير",
        "فبراير",
        "مارس",
        "أبريل",
        "مايو",
        "يونيو",
        "يوليو",
        "أغسطس",
        "سبتمبر",
        "أكتوبر",
        "نوفمبر",
        "ديسمبر",
    )

@Composable
private fun methodLabel(method: PaymentMethod): String =
    stringResource(
        when (method) {
          PaymentMethod.CASH -> R.string.contacts_method_cash
          PaymentMethod.BANK -> R.string.contacts_method_bank
          PaymentMethod.WALLET -> R.string.contacts_method_wallet
          PaymentMethod.WALLET_JAWWAL -> R.string.contacts_method_jawwal
          PaymentMethod.WALLET_PALPAY -> R.string.contacts_method_palpay
        }
    )

@Composable
private fun contactDetailViewModel(contactId: String): ContactDetailViewModel {
  val graph = requireGraph()
  val context = LocalContext.current.applicationContext
  return viewModel(
      factory =
          viewModelFactory {
            initializer { ContactDetailViewModel(graph.contactDetailSource(), contactId, context) }
          }
  )
}

/**
 * «تراجع» on the shared host while a delete waits in the ViewModel's window: the Contact's archive
 * or a Movement's delete. Leaving this screen still queues it; the snackbar ends with that window,
 * here or on the next screen.
 */
@Composable
private fun UndoSnackbar(message: String?, onUndo: () -> Unit) {
  val snackbar = LocalAppSnackbar.current ?: return
  val undo = stringResource(R.string.undo)
  // Only the offer this call showed is withdrawn, never another screen's Undo.
  var shown by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(message) {
    if (message == null) {
      // The window closed while this screen is open: the undo offer goes with it.
      shown?.let { mine ->
        snackbar.host.currentSnackbarData?.takeIf { it.visuals.message == mine }?.dismiss()
      }
      shown = null
      return@LaunchedEffect
    }
    // The whole window is the person's, not spent behind another message.
    snackbar.host.currentSnackbarData?.dismiss()
    shown = message
    snackbar.show(message, undo, UNDO_WINDOW_MS) {
      if (it == SnackbarResult.ActionPerformed) onUndo()
    }
  }
}

/** The ViewModel's undo window (its private `UNDO_WINDOW_MS`); the snackbar closes with it. */
private const val UNDO_WINDOW_MS = 5_000L
