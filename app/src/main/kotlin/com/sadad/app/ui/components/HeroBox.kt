package com.sadad.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sadad.app.ui.theme.sadadBrand

const val HERO_LABEL_TAG = "hero_label"
const val HERO_FIGURE_TAG = "hero_figure"
const val HERO_LINE_TAG = "hero_line"

/**
 * The flat `primaryContainer` box at the top of Home and a contact: [label], the money [figure]
 * (already formatted) in `displayMedium`, and an optional [line] under it. No gradient, no shadow.
 */
@Composable
fun HeroBox(label: String, figure: String, modifier: Modifier = Modifier, line: String? = null) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(28.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      contentColor = sadadBrand.onHero,
  ) {
    Column(Modifier.padding(24.dp)) {
      Text(
          label,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.testTag(HERO_LABEL_TAG),
      )
      MoneyText(
          figure,
          style = MaterialTheme.typography.displayMedium,
          modifier = Modifier.testTag(HERO_FIGURE_TAG),
      )
      if (line != null) {
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp).testTag(HERO_LINE_TAG),
        )
      }
    }
  }
}
