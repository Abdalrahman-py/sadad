package com.sadad.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sadad.app.ui.theme.bold

/** A day group's one heading line. */
@Composable
fun DayHeading(title: String, modifier: Modifier = Modifier) {
  Text(
      title,
      style = MaterialTheme.typography.titleMedium.bold(),
      color = MaterialTheme.colorScheme.onSurface,
      modifier = modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
  )
}
