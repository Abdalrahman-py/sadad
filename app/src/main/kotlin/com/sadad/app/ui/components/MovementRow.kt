package com.sadad.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.ledger.Cents

/**
 * The one Movement row, shared by the Statement, a Contact's page and Home: a tonal card with a
 * tinted circle (Debt red, Payment teal), the name at title size, the time alone and the amount in
 * its tone's colour. A Debt is red with «−» and a Payment teal with «+», whatever the contact kind.
 *
 * The circle tells a screen reader «دين» / «دفعة» and the sign; [name] is the caller's title.
 * [supportingExtra] adds lines under the time (a Contact's balance-after, settled note or delete
 * action); [trailingBelow] sits under the amount when the row is not pending.
 */
@Composable
fun MovementRow(
    name: String,
    kind: MovementKind,
    amount: Cents,
    time: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    pending: Boolean = false,
    supportingExtra: (@Composable () -> Unit)? = null,
    trailingBelow: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
  val scheme = MaterialTheme.colorScheme
  val debt = kind == MovementKind.DEBT
  val tone = if (debt) BalanceTone.OWES else BalanceTone.CREDIT
  val sign = movementSign(kind)
  val kindLabel =
      stringResource(if (debt) R.string.contacts_kind_debt else R.string.contacts_kind_payment)
  val leading: @Composable () -> Unit = {
    MovementCircle(kind, Modifier.semantics { contentDescription = "$kindLabel $sign" })
  }
  val headline: @Composable () -> Unit = {
    if (name.isNotBlank()) {
      Text(name, style = MaterialTheme.typography.titleMedium)
    }
  }
  val supporting: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
          time,
          style = MaterialTheme.typography.bodyMedium,
          color = scheme.onSurfaceVariant,
      )
      if (supportingExtra != null) supportingExtra()
    }
  }
  val trailing: @Composable () -> Unit = {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      MoneyText(
          amount,
          color = toneColor(tone),
          style = MaterialTheme.typography.titleMedium,
      )
      if (pending) PendingBadge() else trailingBelow?.invoke()
    }
  }
  val shapes = ListItemDefaults.shapes(shape = segmentShape(index, count))
  val colors = ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainerLow)
  if (onClick != null) {
    SegmentedListItem(
        onClick = onClick,
        modifier = modifier,
        shapes = shapes,
        colors = colors,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        content = headline,
    )
  } else {
    // A hold with no tap is not a clickable row: no ripple, and TalkBack offers only the hold.
    val hold =
        if (onLongClick == null) Modifier
        else {
          val latest by rememberUpdatedState(onLongClick)
          Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { latest() }) }
              .semantics(mergeDescendants = true) {
                onLongClick(onLongClickLabel) {
                  latest()
                  true
                }
              }
        }
    SegmentedListItem(
        modifier = modifier.then(hold),
        shapes = shapes,
        colors = colors,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        content = headline,
    )
  }
}

/** A Debt is «−» and a Payment «+», for every contact kind. */
fun movementSign(kind: MovementKind): String = if (kind == MovementKind.DEBT) "−" else "+"

/** The 40dp tinted circle: Debt red «−», Payment teal «+». Silent; its row says it. */
@Composable
fun MovementCircle(kind: MovementKind, modifier: Modifier = Modifier) {
  val scheme = MaterialTheme.colorScheme
  val debt = kind == MovementKind.DEBT
  Box(
      modifier
          .size(40.dp)
          .background(if (debt) scheme.errorContainer else scheme.tertiaryContainer, CircleShape),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        painterResource(if (debt) R.drawable.ic_sign_minus else R.drawable.ic_sign_plus),
        contentDescription = null,
        tint = if (debt) scheme.onErrorContainer else scheme.onTertiaryContainer,
        modifier = Modifier.size(24.dp),
    )
  }
}
