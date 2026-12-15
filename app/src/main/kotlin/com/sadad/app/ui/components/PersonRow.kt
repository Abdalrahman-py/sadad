package com.sadad.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.sadad.app.R

/** The phone's last three digits after «…»; empty when the person has no number. */
fun phoneTailText(phone: String): String {
  val tail = phone.filter(Char::isDigit).takeLast(3)
  return if (tail.isEmpty()) "" else "…$tail"
}

/** The solid person icon, decorative: the name beside it says who the row is. */
@Composable
fun PersonIcon(modifier: Modifier = Modifier) {
  Icon(
      painterResource(R.drawable.ic_person_fill),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onPrimaryContainer,
      modifier = modifier.size(24.dp),
  )
}

/** The person icon in its 40dp circle, for headers outside a segmented list. */
@Composable
fun PersonAvatar(supplier: Boolean = false, modifier: Modifier = Modifier) {
  val shape = if (supplier) RoundedCornerShape(12.dp) else CircleShape
  Box(
      modifier
          .size(40.dp)
          .clip(shape)
          .background(MaterialTheme.colorScheme.primaryContainer)
          .clearAndSetSemantics {},
      contentAlignment = Alignment.Center,
  ) {
    PersonIcon()
  }
}

/**
 * One person in the connected Material 3 Expressive list style: the solid person icon, the name,
 * the phone tail and the balance word. People and Quick Add's picker both draw this row, so they
 * never drift apart.
 */
@Composable
fun PersonRow(
    name: String,
    phone: String,
    balance: BalanceWordText,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    supplier: Boolean = false,
    syncFailed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
  val supporting = remember(phone) { phoneTailText(phone) }.ifEmpty { null }
  SegmentedRow(
      index = index,
      count = count,
      headline = name,
      leading = { PersonIcon() },
      supporting = supporting,
      trailing = {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (supplier) Badge { Text(stringResource(R.string.people_supplier)) }
          if (syncFailed) {
            Text(
                stringResource(R.string.contacts_saved_draft),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
            )
          } else {
            BalanceWord(balance)
          }
        }
      },
      onClick = onClick,
      modifier = modifier,
  )
}
