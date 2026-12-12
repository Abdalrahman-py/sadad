package com.sadad.app.feature.quickadd

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sadad.app.LocalGraph
import com.sadad.app.R
import com.sadad.app.ui.components.UndoVisuals
import kotlinx.coroutines.flow.collectLatest

/**
 * The shell's half of [PendingEntries]: the pending entry's snackbar on the shared [host], shown
 * exactly while the entry can be undone, and the app's ON_STOP queues it so nothing is lost.
 */
@Composable
fun PendingEntrySnackbar(host: SnackbarHostState) {
  val pending = LocalGraph.current?.pendingEntries ?: return
  val undo = stringResource(R.string.quickadd_undo)
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { pending.commitAll() }
  LaunchedEffect(pending, host) {
    // A new entry, a commit or an undo cancels the snackbar shown for the old one.
    pending.current.collectLatest { entry ->
      if (entry == null) return@collectLatest
      // One snackbar at a time: the undo is not kept waiting behind another message.
      host.currentSnackbarData?.dismiss()
      val result = host.showSnackbar(UndoVisuals(entry.sentence, undo, entry.windowMs))
      if (result == SnackbarResult.ActionPerformed) pending.undo(entry)
    }
  }
}
