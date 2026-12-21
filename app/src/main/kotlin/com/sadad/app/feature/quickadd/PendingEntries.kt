package com.sadad.app.feature.quickadd

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

/**
 * The saved Quick Add entry inside its undo window (a **Pending entry**), app-scoped so the window
 * outlives the screen. Its commands are already held in the outbox (ticket 181), so a killed app
 * queues them on the next open; the window's end, a new save, or the app stopping queues them now,
 * and «تراجع» deletes them. Each entry is claimed once, so it is queued or discarded, never both.
 */
class PendingEntries(private val windowMs: () -> Long = { UNDO_WINDOW_MS }) {
  constructor(windowMs: Long) : this({ windowMs })

  /** One saved entry: the sentence its snackbar shows and how long «تراجع» stays. */
  class Entry
  internal constructor(
      val sentence: String,
      val windowMs: Long,
      internal val store: QuickAddStore,
      internal val operationIds: List<String>,
  )

  private val mutable = MutableStateFlow<Entry?>(null)

  /** The entry still undoable, or null. One at a time. */
  val current: StateFlow<Entry?> = mutable.asStateFlow()

  /** Starts the window for rows already held; an entry still pending is queued at once. */
  fun add(store: QuickAddStore, operationIds: List<String>, sentence: String) {
    val entry = Entry(sentence, windowMs(), store, operationIds)
    mutable.getAndUpdate { entry }?.let(::release)
    // On the store's jobs: a store closed mid-window leaves the rows held for its next open.
    store.jobs.launch {
      try {
        delay(entry.windowMs)
      } finally {
        commit(entry)
      }
    }
  }

  /** «تراجع»: true when [entry] was still pending and its rows are now being deleted. */
  fun undo(entry: Entry): Boolean {
    if (!mutable.compareAndSet(entry, null)) return false
    // Not cancelled with the store's jobs: a held row left behind would be queued on the next open.
    entry.store.jobs.launch(NonCancellable) {
      runCatching { entry.store.discard(entry.operationIds) }
    }
    return true
  }

  /** The app stops or is asked to trim: whatever is pending is queued now. */
  fun commitAll() {
    mutable.value?.let(::commit)
  }

  private fun commit(entry: Entry) {
    if (mutable.compareAndSet(entry, null)) release(entry)
  }

  private fun release(entry: Entry) {
    entry.store.jobs.launch { entry.store.release(entry.operationIds) }
  }

  companion object {
    /** The window «تراجع» offers without TalkBack, in milliseconds. */
    const val UNDO_WINDOW_MS = 8_000L

    /** The window, lengthened as the user's accessibility timeout asks (TalkBack users). */
    fun windowFor(context: Context): Long {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return UNDO_WINDOW_MS
      val manager =
          context.getSystemService(AccessibilityManager::class.java) ?: return UNDO_WINDOW_MS
      return manager
          .getRecommendedTimeoutMillis(
              UNDO_WINDOW_MS.toInt(),
              AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
          )
          .toLong()
    }
  }
}
