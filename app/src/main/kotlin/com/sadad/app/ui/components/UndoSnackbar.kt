package com.sadad.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** An undo whose window closes after [windowMs]: shown until its owner dismisses it. */
class UndoVisuals(
    override val message: String,
    override val actionLabel: String,
    val windowMs: Long,
) : SnackbarVisuals {
  override val withDismissAction = false
  override val duration = SnackbarDuration.Indefinite
}

const val UNDO_RING_TAG = "snackbar:undo-ring"

/** The shared host: a stock snackbar, with a countdown ring beside «تراجع» for an [UndoVisuals]. */
@Composable
fun AppSnackbarHost(host: SnackbarHostState) {
  SnackbarHost(host) { data ->
    val undo = data.visuals as? UndoVisuals
    if (undo == null) Snackbar(data) else UndoSnackbar(data, undo)
  }
}

@Composable
private fun UndoSnackbar(data: SnackbarData, undo: UndoVisuals) {
  val left = remember(data) { Animatable(1f) }
  LaunchedEffect(data) {
    left.animateTo(0f, tween(undo.windowMs.toInt(), easing = LinearEasing))
  }
  Snackbar(
      action = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          CircularProgressIndicator(
              progress = { left.value },
              modifier = Modifier.size(20.dp).testTag(UNDO_RING_TAG),
              color = SnackbarDefaults.actionColor,
              strokeWidth = 2.dp,
          )
          TextButton(
              onClick = data::performAction,
              colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
          ) {
            Text(undo.actionLabel)
          }
        }
      }
  ) {
    Text(undo.message)
  }
}
