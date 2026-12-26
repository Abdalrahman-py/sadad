package com.sadad.app.feature.quickadd

import android.content.Context
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
      internal val contactId: String,
      internal val store: QuickAddStore,
      internal val operationIds: List<String>,
      /** The person this entry creates; the summaries list them a moment after the hold. */
      internal val newPerson: QuickAddPerson? = null,
  )

  private val mutable = MutableStateFlow<Entry?>(null)

  /** The entry still undoable, or null. One at a time. */
  val current: StateFlow<Entry?> = mutable.asStateFlow()

  /** Entries past their window whose rows are not queued yet: in flight, or the write failed. */
  private val releasing = MutableStateFlow<List<Entry>>(emptyList())
  private val writing = Mutex()

  /** Undos whose rows are still being deleted, by Contact; guarded by [releasing]. */
  private val discarding = mutableListOf<Pair<String, Job>>()

  private val mutableUndone = MutableStateFlow<Entry?>(null)

  /** The last entry «تراجع» deleted, or null: [current] empties the same way when one is queued. */
  val undone: StateFlow<Entry?> = mutableUndone.asStateFlow()

  /** Starts the window for rows already held; an entry still pending is queued at once. */
  fun add(
      store: QuickAddStore,
      contactId: String,
      operationIds: List<String>,
      sentence: String,
      newPerson: QuickAddPerson? = null,
  ): Entry {
    val entry = Entry(sentence, windowMs(), contactId, store, operationIds, newPerson)
    synchronized(releasing) { mutable.getAndUpdate { entry }?.let(::release) }
    // On the store's jobs: a store closed mid-window leaves the rows held for its next open.
    store.jobs.launch {
      try {
        delay(entry.windowMs)
      } finally {
        commit(entry)
      }
    }
    return entry
  }

  /** «تراجع»: true when [entry] was still pending and its rows are now being deleted. */
  fun undo(entry: Entry): Boolean {
    synchronized(releasing) {
      if (!mutable.compareAndSet(entry, null)) return false
      // Not cancelled with the store's jobs: a held row left behind is queued on the next open.
      val job =
          entry.store.jobs.launch(NonCancellable) {
            try {
              entry.store.discard(entry.operationIds)
            } catch (error: CancellationException) {
              throw error
            } catch (error: Exception) {
              Log.w("PendingEntries", "the undone rows stay held", error)
            }
          }
      discarding.removeAll { it.second.isCompleted }
      discarding += entry.contactId to job
    }
    mutableUndone.value = entry
    return true
  }

  /** The app stops or is asked to trim: whatever is pending is queued now. */
  fun commitAll() {
    mutable.value?.let(::commit)
    releasing.value.forEach(::launchRelease)
  }

  /** A new entry for [contactId] starts: it must count the pending one, so that one is queued. */
  fun commitFor(contactId: String) {
    mutable.value?.takeIf { it.contactId == contactId }?.let(::commit)
  }

  /**
   * [commitFor], returning once the ledger shows every entry of [contactId] and no undone one:
   * false when a write failed. Its rows are then still held, and the next call tries again.
   */
  suspend fun settle(contactId: String): Boolean {
    commitFor(contactId)
    val (undone, mine) =
        synchronized(releasing) {
          discarding.filter { it.first == contactId }.map { it.second } to
              releasing.value.filter { it.contactId == contactId }
        }
    undone.joinAll()
    return mine.all { queue(it) }
  }

  /** Locked, so [settle] never sees an entry that is in neither [current] nor [releasing]. */
  private fun commit(entry: Entry) {
    synchronized(releasing) { if (mutable.compareAndSet(entry, null)) release(entry) }
  }

  private fun release(entry: Entry) {
    releasing.update { it + entry }
    launchRelease(entry)
  }

  private fun launchRelease(entry: Entry) {
    entry.store.jobs.launch { queue(entry) }
  }

  /** Queues [entry]'s rows once; true when they are queued. */
  private suspend fun queue(entry: Entry): Boolean = writing.withLock {
    // A closed store queues its held rows when it opens again.
    if (entry in releasing.value && entry.store.jobs.isActive) {
      try {
        entry.store.release(entry.operationIds)
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Log.w("PendingEntries", "the rows stay held", error)
        return@withLock false
      }
    }
    releasing.update { it - entry }
    true
  }

  companion object {
    /** The window «تراجع» offers without TalkBack, in milliseconds. */
    const val UNDO_WINDOW_MS = 4_000L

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
