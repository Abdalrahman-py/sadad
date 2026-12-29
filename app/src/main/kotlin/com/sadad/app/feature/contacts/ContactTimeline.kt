package com.sadad.app.feature.contacts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.ui.components.DayHeading
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.components.MovementRow
import com.sadad.app.ui.components.balanceWord
import com.sadad.app.ui.components.formatAmount
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.formatDayMonthAndOtherYear
import com.sadad.app.ui.components.formatTime
import com.sadad.app.ui.components.toneColor
import com.sadad.ledger.Cents
import com.sadad.ledger.PaymentMethod
import java.time.LocalDate

@Composable
internal fun TimelineHead() {
  Text(
      stringResource(R.string.contacts_movements_title),
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.padding(top = 8.dp).semantics { heading() },
  )
}

/**
 * Each day's heading and its segmented group. [keyPrefix] keeps a day that shows in both the open
 * and the settled list from repeating a key.
 */
internal fun LazyListScope.timelineItems(
    days: List<ContactDay>,
    today: LocalDate,
    keyPrefix: String,
    itemModifier: LazyItemScope.() -> Modifier = { Modifier },
    movementRow: @Composable (ContactMovement, balanceAfter: Long, index: Int, count: Int) -> Unit,
) {
  for ((day, rows) in days) {
    item(key = "${keyPrefix}day:$day", contentType = "day") {
      Box(itemModifier()) { DayHeading(dayTitle(day, today)) }
    }
    itemsIndexed(rows, key = { _, it -> it.movement.id }, contentType = { _, _ -> "movement" }) {
        index,
        row ->
      Box(itemModifier()) { movementRow(row.movement, row.balanceAfter, index, rows.size) }
    }
  }
}

/** «اليوم», «أمس», else «11 نوفمبر», with the year when it is not this one. */
@Composable
private fun dayTitle(day: LocalDate, today: LocalDate): String =
    when (day) {
      today -> stringResource(R.string.contacts_day_today)
      today.minusDays(1) -> stringResource(R.string.contacts_day_yesterday)
      else -> formatDayMonthAndOtherYear(day, today)
    }

/** «المسددة (N)» and its arrow: opens and closes the settled rows. */
@Composable
internal fun SettledHead(count: Int, open: Boolean, onToggle: () -> Unit) {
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

/**
 * One entry as row [index] of [count] on its day: the shared Movement row with the note (or the
 * type word) as its title, the time, the amount, and the balance it left behind. A two-second hold
 * offers the delete; a refused one says why when tried.
 */
@Composable
internal fun ContactMovementRow(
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
  val after = balanceWord(afterNet)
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
                            contentDescription = after.figureSpoken
                          },
                  )
                }
              }
            }
          },
      // A tap only puts away the delete that the hold brought out.
      onClick = if (showDelete) ({ showDelete = false }) else null,
      onLongClick = if (offersDelete) ({ showDelete = true }) else null,
      onLongClickLabel = deleteLabel.takeIf { offersDelete },
  )
}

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
