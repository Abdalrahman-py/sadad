package com.sadad.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sadad.app.R

/** One pill: its value, its label and an optional count shown after the label. */
data class Chip<T>(val value: T, val label: String, val count: Int? = null)

/**
 * A horizontally scrolling single-select row of pill chips; each chip reports its selected state,
 * the `aria-pressed` of the boards, read as one choice of a group.
 */
@Composable
fun <T> ChipRow(
    chips: List<Chip<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    tagFor: (T) -> String? = { null },
    horizontalPadding: Dp = 16.dp,
) {
  Row(
      modifier =
          modifier
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = horizontalPadding)
              .selectableGroup(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    for (chip in chips) {
      PillChip(chip, chip.value == selected, tagFor(chip.value)) { onSelect(chip.value) }
    }
  }
}

/** The same pills wrapped over as many lines as they need, for a list that should all be seen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipFlow(
    chips: List<Chip<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
  FlowRow(
      modifier = modifier.fillMaxWidth().selectableGroup(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    for (chip in chips) PillChip(chip, chip.value == selected, null) { onSelect(chip.value) }
  }
}

/** Tag of the check icon a selected chip shows, for tests. */
internal const val CHIP_CHECK_TAG = "chip_check"

@Composable
private fun <T> PillChip(chip: Chip<T>, on: Boolean, tag: String?, onClick: () -> Unit) {
  FilterChip(
      selected = on,
      onClick = onClick,
      label = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(chip.label)
          if (chip.count != null) Text(chip.count.toString())
        }
      },
      // A check mark, so the choice is not shown by colour alone.
      leadingIcon =
          if (on) {
            {
              Icon(
                  painterResource(R.drawable.ic_check),
                  contentDescription = null,
                  modifier = Modifier.size(FilterChipDefaults.IconSize).testTag(CHIP_CHECK_TAG),
              )
            }
          } else null,
      modifier =
          (if (tag != null) Modifier.testTag(tag) else Modifier).semantics {
            role = Role.RadioButton
          },
  )
}
