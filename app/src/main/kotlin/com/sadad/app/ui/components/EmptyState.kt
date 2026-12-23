package com.sadad.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sadad.app.R

/**
 * The boards' empty card: an icon on a 72dp `surfaceContainerHighest` tile, a title and a muted
 * hint, centred on a stock card.
 */
@Composable
fun EmptyState(
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ic_ledger,
) {
  val scheme = MaterialTheme.colorScheme
  Card(
      modifier = modifier,
      colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
  ) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      EmptyIcon(icon)
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
      )
      if (!detail.isNullOrBlank()) {
        Text(
            text = detail,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
      }
    }
  }
}

/**
 * A screen with nothing in it yet: the icon on its tile, one line, then the screen's actions (none,
 * one, or the picker's two), all centred in the space [modifier] gives it.
 */
@Composable
fun CentredEmpty(
    line: String?,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ic_ledger,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
  Column(
      modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
  ) {
    EmptyIcon(icon)
    if (line != null) {
      Text(
          text = line,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
      )
    }
    actions()
  }
}

/** Decorative: the line under it says what is empty. */
@Composable
private fun EmptyIcon(icon: Int) {
  val scheme = MaterialTheme.colorScheme
  Box(
      Modifier.size(72.dp).background(scheme.surfaceContainerHighest, RoundedCornerShape(24.dp)),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(36.dp),
    )
  }
}
