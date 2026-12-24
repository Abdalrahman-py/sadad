package com.sadad.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import com.sadad.app.R

/** Names the filter that is on, so a list is never narrowed without the user seeing why. */
@Composable
fun ActiveFilterChip(name: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
  val clear = stringResource(R.string.filter_clear, name)
  InputChip(
      selected = true,
      onClick = onClear,
      label = { Text(name) },
      trailingIcon = {
        Icon(
            painterResource(R.drawable.ic_close),
            contentDescription = null,
            modifier = Modifier.size(InputChipDefaults.IconSize),
        )
      },
      // One button that says what it removes.
      modifier =
          modifier.clearAndSetSemantics {
            contentDescription = clear
            role = Role.Button
            onClick {
              onClear()
              true
            }
          },
  )
}
