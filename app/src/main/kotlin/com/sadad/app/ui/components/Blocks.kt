package com.sadad.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.ui.theme.sadadBrand

/*
 * The blocks the boards repeat across screens: the white panel, the step intro, the brand block,
 * the keypad and the PIN dots. Screens build from these so one change reaches every board.
 */

/**
 * The panel of the sign-in and password boards: a stock [OutlinedCard] on `surfaceContainerLowest`,
 * no shadow (Q20).
 */
@Composable
fun SadadPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
  OutlinedCard(
      modifier = modifier.fillMaxWidth(),
      colors =
          CardDefaults.outlinedCardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
          ),
  ) {
    Column(
        modifier = Modifier.padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
  }
}

/** «الخطوة 1 من 2 · أول دخول», then the title and its one-line explanation. */
@Composable
fun StepIntro(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
) {
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (eyebrow != null) {
      Text(eyebrow, color = muted, style = MaterialTheme.typography.labelMedium)
    }
    Text(
        title,
        modifier = Modifier.semantics { heading() },
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.headlineSmall,
    )
    if (subtitle != null) {
      Text(subtitle, color = muted, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

/** The logo, «سدد» and the tagline, centred, as the sign-in board opens. */
@Composable
fun SadadBrand(modifier: Modifier = Modifier, logoSize: Dp = 72.dp, tagline: Boolean = true) {
  Column(
      modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SadadLogo(logoSize, dark = sadadBrand.isDark)
    Text(
        stringResource(R.string.brand_name),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.headlineLarge,
    )
    if (tagline) {
      Text(
          stringResource(R.string.brand_tagline),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyLarge,
          textAlign = TextAlign.Center,
      )
    }
  }
}

/** One key of [SadadKeypad]: a digit, delete, or an action such as the fingerprint. */
sealed interface KeypadKey {
  data class Char(val label: String) : KeypadKey

  data class Delete(val description: String) : KeypadKey

  data class Action(val icon: Int, val description: String, val onClick: () -> Unit) : KeypadKey

  /** An empty cell that keeps the grid when an action is not offered. */
  data object Blank : KeypadKey
}

/**
 * The lock's 3×4 keypad, read left to right inside the right-to-left page: digits are stock tonal
 * pill keys, delete and the actions are plain text buttons on the page colour.
 */
@Composable
fun SadadKeypad(
    keys: List<KeypadKey>,
    onChar: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    tagFor: (KeypadKey) -> String? = { null },
) {
  val digit = MaterialTheme.typography.headlineMedium
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      keys.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          row.forEach { key ->
            val tag = tagFor(key)
            val keyModifier =
                Modifier.weight(1f)
                    .height(60.dp)
                    .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            when (key) {
              is KeypadKey.Char ->
                  FilledTonalButton(
                      onClick = { onChar(key.label) },
                      shapes = ButtonDefaults.shapes(),
                      contentPadding = PaddingValues(0.dp),
                      modifier = keyModifier,
                  ) {
                    Text(key.label, style = digit)
                  }
              is KeypadKey.Delete ->
                  TextButton(
                      onClick = onDelete,
                      shapes = ButtonDefaults.shapes(),
                      modifier = keyModifier,
                  ) {
                    Icon(
                        painterResource(R.drawable.ic_backspace),
                        key.description,
                        Modifier.size(24.dp),
                    )
                  }
              is KeypadKey.Action ->
                  TextButton(
                      onClick = key.onClick,
                      shapes = ButtonDefaults.shapes(),
                      modifier = keyModifier,
                  ) {
                    Icon(painterResource(key.icon), key.description, Modifier.size(28.dp))
                  }
              KeypadKey.Blank -> Box(keyModifier)
            }
          }
        }
      }
    }
  }
}

/** The PIN dots: [count] rings, the first [filled] filled; each new dot pops in. */
@Composable
fun PinDots(filled: Int, count: Int, description: String, modifier: Modifier = Modifier) {
  val ink = MaterialTheme.colorScheme.primary
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      repeat(count) { i ->
        val on = i < filled
        val grow by animateFloatAsState(if (on) 1f else 0f, tween(140), label = "dot")
        Box(Modifier.size(16.dp).border(2.dp, ink, CircleShape), Alignment.Center) {
          Box(Modifier.size(16.dp).scale(grow).background(ink, CircleShape))
        }
      }
    }
  }
}

/**
 * Renders [content] at once. The entrance fade is gone (ticket 201); ticket 208 removes the
 * wrappers from the screens.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun Appear(delayMillis: Int = 0, content: @Composable () -> Unit) = content()
