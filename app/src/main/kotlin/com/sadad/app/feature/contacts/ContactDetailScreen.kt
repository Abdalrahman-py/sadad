package com.sadad.app.feature.contacts

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.lock.AppLock
import com.sadad.app.requireGraph
import com.sadad.app.ui.LocalAppSnackbar
import com.sadad.app.ui.ShowSnackbar
import com.sadad.app.ui.components.Appear
import com.sadad.app.ui.components.BalanceTone
import com.sadad.app.ui.components.ConfirmDialog
import com.sadad.app.ui.components.EmptyState
import com.sadad.app.ui.components.HeroBox
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.PendingBadge
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SadadButtonStyle
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.StickyActions
import com.sadad.app.ui.components.balanceWord
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.formatDate
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.segmentShape
import com.sadad.app.ui.components.toneColor
import com.sadad.app.ui.theme.sadadPalette
import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import com.sadad.ledger.PaymentMethod
import java.time.YearMonth
import kotlinx.coroutines.launch

internal object ContactsTag {
  const val TITLE = "contact:title"
  const val MOVEMENTS = "contact:movements"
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
 * and the two sticky buttons that record for this person. Edit is a button in the header; WhatsApp,
 * the statement and archive sit in the ⋯ menu.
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
  val onWhatsApp: () -> Unit = {
    val number = viewModel.whatsAppNumber()
    if (number == null) {
      viewModel.reportError(context.getString(R.string.contacts_whatsapp_invalid))
    } else {
      try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number")))
        // Armed only after a successful launch: a failed one must not bypass the PIN.
        AppLock.get(context).skipNextLock()
      } catch (_: ActivityNotFoundException) {
        viewModel.reportError(context.getString(R.string.contacts_whatsapp_missing))
      }
    }
  }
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
  val viewConfiguration = LocalViewConfiguration.current
  val movementPressConfiguration =
      remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
          override val longPressTimeoutMillis = 2_000L
        }
      }

  Column(modifier.fillMaxSize()) {
    ContactTopBar(
        state = state,
        onBack = onBack,
        onEdit = onEdit,
        onArchive = viewModel::requestDelete,
    )
    Box(Modifier.weight(1f)) {
      LazyColumn(
          Modifier.fillMaxSize().testTag(ContactsTag.MOVEMENTS),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
          verticalArrangement = Arrangement.spacedBy(SegmentedGap),
      ) {
        item(key = "identity") { Appear { Identity(state, supplier) } }
        if (state.syncFailure != null) {
          item(key = "sync-failure") {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                  stringResource(R.string.contacts_saved_draft),
                  color = sadadPalette.owes,
                  style = MaterialTheme.typography.titleSmall,
              )
              Text(
                  stringResource(R.string.contacts_sync_failed, state.syncFailure.orEmpty()),
                  color = sadadPalette.owes,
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
          item(key = "draft-info") { InfoCard(state) }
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
              Text(formatCents(debt.amountCents), color = sadadPalette.owes)
              debt.note?.let { Text(it) }
              debt.dueDate?.let { Text(it) }
            }
          }
        } else if (!state.missing) {
          item(key = "balance") { Appear(delayMillis = 60) { Hero(net, supplier) } }
          item(key = "reach") {
            ReachButtons(
                hasPhone = state.phone.isNotBlank(),
                onCall = onCall,
                onWhatsApp = onWhatsApp,
                onShare = onShare,
            )
          }
          item(key = "info") { Appear(delayMillis = 100) { InfoCard(state) } }
          item(key = "timeline-head") {
            TimelineHead(state.newestFirst, viewModel::toggleOrder)
          }
          if (state.timeline.isEmpty()) {
            item(key = "empty") {
              EmptyState(
                  title = stringResource(R.string.contacts_no_movements),
                  detail = stringResource(R.string.contacts_no_movements_detail),
                  modifier = Modifier.fillMaxWidth(),
              )
            }
          } else {
            val positions = segmentPositions(state.timeline)
            items(
                state.timeline,
                key = { row ->
                  when (row) {
                    is ContactTimelineRow.Month -> "month:${row.month}"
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
              when (row) {
                is ContactTimelineRow.Month -> MonthHeader(row.month)
                is ContactTimelineRow.Movement ->
                    CompositionLocalProvider(
                        LocalViewConfiguration provides movementPressConfiguration
                    ) {
                      val (index, count) = positions.getValue(row.movement.id)
                      MovementRow(
                          row.movement,
                          row.balanceAfter,
                          index = index,
                          count = count,
                          onDelete = { viewModel.askDeleteMovement(row.movement.id) },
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
                balanceWord(net).spoken,
                balanceWord(state.netAfterDeleting(movement)).spoken,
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

/** Back «رجوع إلى الأشخاص» at the start; edit and ⋯ «خيارات أخرى» (archive) at the end. */
@Composable
private fun ContactTopBar(
    state: ContactDetailState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
) {
  var open by rememberSaveable { mutableStateOf(false) }
  Row(
      Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(onClick = onBack) {
      Icon(painterResource(R.drawable.ic_back), stringResource(R.string.contacts_back))
    }
    Box(Modifier.weight(1f))
    if (state.missing || !state.loaded || state.syncFailure != null) return@Row
    IconButton(onClick = onEdit) {
      Icon(painterResource(R.drawable.ic_pencil), stringResource(R.string.contacts_edit))
    }
    if (!state.canDeleteContacts) return@Row
    Box {
      IconButton(onClick = { open = true }, modifier = Modifier.testTag(ContactsTag.MENU)) {
        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.contacts_more))
      }
      DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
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

/** Call, WhatsApp and the statement, as three tonal icon buttons under the balance. */
@Composable
private fun ReachButtons(
    hasPhone: Boolean,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
) {
  Row(
      Modifier.fillMaxWidth().padding(vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
  ) {
    FilledTonalIconButton(onClick = onCall, enabled = hasPhone) {
      Icon(painterResource(R.drawable.ic_phone), stringResource(R.string.contacts_call))
    }
    FilledTonalIconButton(onClick = onWhatsApp) {
      Icon(painterResource(R.drawable.ic_whatsapp), stringResource(R.string.contacts_whatsapp))
    }
    FilledTonalIconButton(onClick = onShare) {
      Icon(painterResource(R.drawable.ic_share), stringResource(R.string.contacts_share))
    }
  }
}

/** The 56dp initials (round for a customer, squared for a supplier), the name and its line. */
@Composable
private fun Identity(state: ContactDetailState, supplier: Boolean) {
  val p = sadadPalette
  if (state.missing) {
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          stringResource(R.string.contacts_missing),
          color = p.text,
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.testTag(ContactsTag.TITLE),
      )
      Text(stringResource(R.string.contacts_missing_detail), color = p.muted, fontSize = 14.sp)
    }
    return
  }
  val type =
      stringResource(
          if (supplier) R.string.contacts_type_supplier else R.string.contacts_type_customer
      )
  Row(
      Modifier.fillMaxWidth().padding(bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    val initials = state.name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull() }
    Box(
        Modifier.size(56.dp)
            .background(p.soft, RoundedCornerShape(if (supplier) 16.dp else 28.dp))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
      Text(
          initials.joinToString(""),
          color = if (p.isDark) p.accent else p.primary,
          style = MaterialTheme.typography.titleLarge,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(
          state.name,
          color = p.text,
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.testTag(ContactsTag.TITLE).semantics { heading() },
      )
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val kind = listOf(type, state.category).filter { it.isNotBlank() }.joinToString(" · ")
        Text(kind, color = p.muted, fontSize = 13.sp, lineHeight = 20.sp)
        if (state.phone.isNotBlank()) {
          Text("·", color = p.muted, fontSize = 13.sp)
          Text(
              state.phone,
              color = p.muted,
              style =
                  TextStyle(
                      fontSize = 13.sp,
                      lineHeight = 20.sp,
                      textDirection = TextDirection.Ltr,
                  ),
          )
        }
      }
    }
  }
}

/** The shared hero box: «عليه / له / مسدد», the amount, and why a supplier's balance is theirs. */
@Composable
private fun Hero(net: Long, supplier: Boolean) {
  HeroBox(
      label = balanceWord(net).word,
      figure = formatShekels(Cents(Math.abs(net))),
      line = if (supplier && net < 0) stringResource(R.string.contacts_supplier_explain) else null,
  )
}

/** What is known about the person: number, category and notes; a hint when nothing is. */
@Composable
private fun InfoCard(state: ContactDetailState) {
  val p = sadadPalette
  val rows =
      listOf(
          Triple(R.string.contacts_info_phone, state.phone, true),
          Triple(R.string.contacts_info_category, state.category, false),
          Triple(R.string.contacts_info_note, state.note, false),
      )
  Column(
      Modifier.fillMaxWidth()
          .padding(bottom = 12.dp)
          .background(p.card, RoundedCornerShape(12.dp))
          .border(1.dp, p.line, RoundedCornerShape(12.dp))
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    rows.forEach { (label, value, ltr) ->
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
      ) {
        Text(
            stringResource(label),
            color = p.muted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            modifier = Modifier.width(72.dp),
        )
        Text(
            value.ifBlank { stringResource(R.string.contacts_info_none) },
            color = if (value.isBlank()) p.muted else p.text,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
            style =
                if (ltr && value.isNotBlank()) {
                  LocalTextStyle.current.copy(
                      textDirection = TextDirection.Ltr,
                      fontSize = 14.sp,
                      lineHeight = 21.sp,
                  )
                } else {
                  LocalTextStyle.current
                },
            modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/** «الحركات», «الرصيد بعد كل حركة», and the order pill that flips newest and oldest first. */
@Composable
private fun TimelineHead(newestFirst: Boolean, onToggle: () -> Unit) {
  val p = sadadPalette
  val label =
      stringResource(if (newestFirst) R.string.contacts_newest else R.string.contacts_oldest)
  val description = stringResource(R.string.contacts_order, label)
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(
          stringResource(R.string.contacts_movements_title),
          color = p.text,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.semantics { heading() },
      )
      Text(stringResource(R.string.contacts_after_each), color = p.muted, fontSize = 12.sp)
    }
    Surface(
        onClick = onToggle,
        color = p.card,
        contentColor = if (p.isDark) p.accent else p.primary,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, p.line),
        modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = description },
    ) {
      Row(
          Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(painterResource(R.drawable.ic_sort), null, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun MonthHeader(month: YearMonth) {
  Text(
      "${MONTHS[month.monthValue - 1]} ${month.year}",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.titleSmall,
      modifier =
          Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).semantics {
            heading()
          },
  )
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
 * One entry as row [index] of [count] in its month: the sign, what it was and when, its amount, and
 * the balance it left behind. A two-second hold offers the delete.
 */
@Composable
private fun MovementRow(
    movement: ContactMovement,
    afterNet: Long,
    index: Int,
    count: Int,
    onDelete: () -> Unit,
) {
  var showDelete by rememberSaveable(movement.id) { mutableStateOf(false) }
  val deleteLabel =
      stringResource(
          if (movement.kind == MovementKind.DEBT) R.string.contacts_delete_debt_action
          else R.string.contacts_delete_payment_action
      )
  val scheme = MaterialTheme.colorScheme
  val debt = movement.kind == MovementKind.DEBT
  val title =
      stringResource(
          when {
            debt && movement.direction == Direction.PAYABLE -> R.string.contacts_kind_payable
            debt -> R.string.contacts_kind_debt
            movement.direction == Direction.PAYABLE -> R.string.contacts_kind_outgoing_payment
            else -> R.string.contacts_kind_payment
          }
      ) + (movement.method?.let { " · " + methodLabel(it) } ?: "")
  val meta = listOf(formatDate(movement.createdAt), movement.note).filter { it.isNotBlank() }
  val afterWord = balanceWord(afterNet)
  val shapes = ListItemDefaults.shapes(shape = segmentShape(index, count))
  val colors = ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainerLow)
  val leading: @Composable () -> Unit = {
    Box(
        Modifier.size(40.dp)
            .background(scheme.primaryContainer, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          painterResource(if (debt) R.drawable.ic_sign_minus else R.drawable.ic_sign_plus),
          null,
          tint = scheme.onPrimaryContainer,
          modifier = Modifier.size(24.dp),
      )
    }
  }
  val supporting: @Composable () -> Unit = {
    Column {
      Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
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
        movement.canDelete && showDelete ->
            TextButton(
                onClick = {
                  showDelete = false
                  onDelete()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
            ) {
              Text(deleteLabel)
            }
        movement.blockedReason != null ->
            Text(movement.blockedReason, style = MaterialTheme.typography.bodySmall)
      }
    }
  }
  val trailing: @Composable () -> Unit = {
    Column(horizontalAlignment = Alignment.End) {
      MoneyText(
          movement.amount,
          style = MaterialTheme.typography.titleMedium,
          color = toneColor(if (debt) BalanceTone.OWES else BalanceTone.CREDIT),
      )
      if (movement.pending) {
        PendingBadge()
      } else {
        Text(
            listOfNotNull(afterWord.word, afterWord.amount).joinToString(" "),
            color = toneColor(afterWord.tone),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { contentDescription = afterWord.spoken },
        )
      }
    }
  }
  val headline: @Composable () -> Unit = {
    Text(title, style = MaterialTheme.typography.bodyLarge)
  }
  if (movement.canDelete) {
    SegmentedListItem(
        onClick = { showDelete = false },
        shapes = shapes,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        onLongClick = { showDelete = true },
        onLongClickLabel = deleteLabel,
        colors = colors,
        content = headline,
    )
  } else {
    SegmentedListItem(
        shapes = shapes,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        colors = colors,
        content = headline,
    )
  }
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
