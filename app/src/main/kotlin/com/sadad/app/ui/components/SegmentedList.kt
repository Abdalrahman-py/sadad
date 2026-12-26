package com.sadad.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Space between rows of a segmented group (the library's `SegmentedGap` is 2dp). */
val SegmentedGap = 3.dp

private val Outer = 28.dp
private val Inner = 8.dp

/**
 * Row [index] of [count] in a segmented group: 28dp on the group's outside, 8dp where rows meet.
 * Own shape because `ListItemDefaults.segmentedShapes` takes its outside from the theme's 16dp
 * `large`.
 */
fun segmentShape(index: Int, count: Int): RoundedCornerShape {
  val top = if (index == 0) Outer else Inner
  val bottom = if (index == count - 1) Outer else Inner
  return RoundedCornerShape(top, top, bottom, bottom)
}

/**
 * One row of a segmented group, row [index] of [count]; put [SegmentedGap] between rows. [leading]
 * sits in a 40dp `primaryContainer` circle (initials or an icon); [trailing] is the amount, a
 * switch or a chevron. Tappable only when [onClick] is set. [headlineStyle] and [headlineMaxLines]
 * let a caller give the headline more presence (the person row's title-size name); a bounded
 * headline is cut with «…» on its last line.
 */
@Composable
fun SegmentedRow(
    index: Int,
    count: Int,
    headline: String,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    headlineStyle: TextStyle? = null,
    headlineMaxLines: Int = Int.MAX_VALUE,
    supportingStyle: TextStyle? = null,
    supportingMaxLines: Int = Int.MAX_VALUE,
    /** Under [supporting]: actions too wide for [trailing]. */
    below: (@Composable () -> Unit)? = null,
) {
  val shapes = ListItemDefaults.shapes(shape = segmentShape(index, count))
  val colors =
      ListItemDefaults.segmentedColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow
      )
  val leadingCircle: @Composable () -> Unit = { RowCircle(leading) }
  val supportingText: (@Composable () -> Unit)? = supporting?.let {
    {
      Text(
          it,
          style = supportingStyle ?: MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = supportingMaxLines,
          overflow =
              if (supportingMaxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
      )
    }
  }
  val underHeadline: (@Composable () -> Unit)? =
      if (below == null) supportingText
      else {
        {
          Column {
            supportingText?.invoke()
            below()
          }
        }
      }
  val headlineText: @Composable () -> Unit = {
    Text(
        headline,
        style = headlineStyle ?: MaterialTheme.typography.bodyLarge,
        maxLines = headlineMaxLines,
        overflow =
            if (headlineMaxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
  }
  if (onClick == null) {
    SegmentedListItem(
        shapes = shapes,
        modifier = modifier,
        leadingContent = leadingCircle,
        trailingContent = trailing,
        supportingContent = underHeadline,
        colors = colors,
        content = headlineText,
    )
  } else {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        leadingContent = leadingCircle,
        trailingContent = trailing,
        supportingContent = underHeadline,
        colors = colors,
        content = headlineText,
    )
  }
}

/** Decorative: the row's headline says who or what it is. */
@Composable
private fun RowCircle(content: @Composable () -> Unit) {
  Box(
      Modifier.size(40.dp)
          .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
          .clearAndSetSemantics {},
      contentAlignment = Alignment.Center,
  ) {
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer,
        content = content,
    )
  }
}
