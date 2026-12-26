package com.sadad.app.feature.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.data.ledger.RefusedKind
import com.sadad.app.ui.LocalAppSnackbar
import com.sadad.app.ui.components.formatDayMonthAndOtherYear
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.isolated
import com.sadad.app.ui.components.segmentShape
import java.time.ZoneId

/** «لم تُقبل على هذا الجهاز»: the refused entries, above everything else on the page. */
internal fun LazyListScope.refusedItems(
    lines: List<RefusedLine>,
    refused: RefusedEntries,
    onOpenContact: (String) -> Unit,
) {
  item(key = "refused-head") {
    Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
          stringResource(R.string.refused_title),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.semantics { heading() },
      )
      Text(
          stringResource(R.string.refused_note),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
  itemsIndexed(lines, key = { _, line -> "refused:" + line.entry.operationId }) { index, line ->
    RefusedRow(
        line,
        index,
        lines.size,
        refused,
        onOpenContact,
        Modifier.animateItem().padding(bottom = if (index == lines.lastIndex) 16.dp else 0.dp),
    )
  }
}

/** One refused entry in red: who, what, when, and in words that it was refused and why. */
@Composable
private fun RefusedRow(
    line: RefusedLine,
    index: Int,
    count: Int,
    refused: RefusedEntries,
    onOpenContact: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val entry = line.entry
  val scheme = MaterialTheme.colorScheme
  val snackbar = LocalAppSnackbar.current
  val dismissing by refused.dismissing.collectAsState()
  val dismissed = stringResource(R.string.refused_dismissed)
  val waiting = stringResource(R.string.refused_waiting)
  val undo = stringResource(R.string.reminder_undo)
  val shapes = ListItemDefaults.shapes(shape = segmentShape(index, count))
  val colors = ListItemDefaults.segmentedColors(containerColor = scheme.errorContainer)
  val headline: @Composable () -> Unit = {
    Text(
        entry.name ?: stringResource(R.string.refused_unknown_person),
        color = scheme.onErrorContainer,
        style = MaterialTheme.typography.titleMedium,
    )
  }
  val supporting: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
          stringResource(
              when (entry.kind) {
                RefusedKind.DEBT -> R.string.refused_debt
                RefusedKind.CREDIT -> R.string.refused_credit
                RefusedKind.PAYMENT -> R.string.refused_payment
              },
              // Unbreakable: a wrapped line must not part the shekel from its number.
              isolated(formatShekels(entry.amount).replace(' ', '\u00A0')),
              formatDayMonthAndOtherYear(
                  entry.createdAt.atZone(ZoneId.systemDefault()).toLocalDate()
              ),
          ),
          color = scheme.onErrorContainer,
          style = MaterialTheme.typography.bodyLarge,
      )
      Text(
          stringResource(
              R.string.refused_reason,
              line.reason ?: stringResource(R.string.refused_unsendable),
          ),
          color = scheme.onErrorContainer,
          style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
  val leading: @Composable () -> Unit = {
    Icon(
        painterResource(R.drawable.ic_alert),
        contentDescription = null,
        tint = scheme.onErrorContainer,
        modifier = Modifier.size(24.dp),
    )
  }
  val trailing: @Composable () -> Unit = {
    TextButton(
        onClick = {
          if (snackbar != null) {
            if (entry.group == null) snackbar.show(waiting)
            else refused.dismiss(entry, snackbar, dismissed, undo)
          }
        },
        enabled = entry.group.orEmpty().none { it in dismissing },
        colors = ButtonDefaults.textButtonColors(contentColor = scheme.onErrorContainer),
    ) {
      Text(stringResource(R.string.refused_dismiss))
    }
  }
  val contactId = entry.contactId
  if (contactId == null) {
    SegmentedListItem(
        shapes = shapes,
        modifier = modifier,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        colors = colors,
        content = headline,
    )
  } else {
    SegmentedListItem(
        onClick = { onOpenContact(contactId) },
        shapes = shapes,
        modifier = modifier,
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = supporting,
        colors = colors,
        content = headline,
    )
  }
}
