package com.sadad.app.feature.notifications

import android.util.Log
import androidx.compose.material3.SnackbarResult
import com.sadad.app.data.ledger.RefusedEntry
import com.sadad.app.data.ledger.isRefusedEntry
import com.sadad.app.data.session.StoreScope
import com.sadad.app.ui.AppSnackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One refused entry and why, in words; a null [reason] means this phone can never send it. */
data class RefusedLine(val entry: RefusedEntry, val reason: String?)

/**
 * The open store's refused Debts and Payments, for the Notifications page and the bell, and their
 * «تجاهل». One per process, so an entry inside its undo window stays known when the page is left
 * and opened again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RefusedEntries(
    private val current: StateFlow<StoreScope?>,
    private val reasonOf: (String) -> String,
) {
  val lines: Flow<List<RefusedLine>> =
      current
          .flatMapLatest { it?.personLedger?.refused() ?: flowOf(emptyList()) }
          .map { entries -> entries.map { RefusedLine(it, it.code?.let(reasonOf)) } }
          .flowOn(Dispatchers.Default)

  val count: Flow<Int> = current.flatMapLatest { scope ->
    scope?.outbox?.rows?.map { rows -> rows.count { it.isRefusedEntry } } ?: flowOf(0)
  }

  private val mutableDismissing = MutableStateFlow<Set<String>>(emptySet())

  /** The operations whose undo snackbar is still up. */
  val dismissing: StateFlow<Set<String>> = mutableDismissing.asStateFlow()

  /**
   * Deletes [entry] and what depends on it once the snackbar passes without «تراجع». Anything that
   * cuts the wait short (the app or the store closes, the write fails) leaves the entry listed.
   */
  fun dismiss(entry: RefusedEntry, snackbar: AppSnackbar, message: String, undo: String) {
    val store = current.value ?: return
    val group = entry.group ?: return
    // One window per entry: undoing one of two would not stop the other from deleting it.
    if (group.any { it in dismissing.value }) return
    mutableDismissing.update { it + group }
    snackbar
        .show(message, undo) { result ->
          if (result != SnackbarResult.ActionPerformed) delete(store, entry.operationId)
        }
        .invokeOnCompletion { mutableDismissing.update { it - group } }
  }

  private suspend fun delete(store: StoreScope, operationId: String) =
      // On the store's jobs: once it has closed, nothing runs against its database.
      store.jobs
          .launch {
            try {
              store.outbox.dismiss(operationId)
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (error: Exception) {
              Log.w("RefusedEntries", "the entry stays listed", error)
            }
          }
          .join()
}
