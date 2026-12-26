package com.sadad.app.feature.contacts

import com.sadad.app.AppGraph
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.ledger.ContactRecords
import com.sadad.app.data.session.Account
import com.sadad.app.permissions
import com.sadad.ledger.ContactView
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.Origin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** What the Contact page reads from the open store. */
interface ContactDetailSource {
  /** The one contact's records; other people's rows are not read for their page. */
  fun records(contactId: String): Flow<ContactRecords?>

  /** The stored summary row Home and People read; null until one is written. */
  fun summary(contactId: String): Flow<ContactSummaryEntity?>

  val permissions: Flow<Map<String, Boolean>>

  /** The Arabic sentence for a server refusal [code]. */
  fun refusalText(code: String): String

  /** The open store's account, for the statement's header; null while no store is open. */
  fun account(): Account?

  /** The store as it is now, or null when none is open. */
  fun open(): ContactDetailStore?
}

/** The open store, for the writes the page makes. */
interface ContactDetailStore {
  suspend fun archive(contactId: String, reason: String): Result<Unit>

  /** Drops a refused new person and the debts saved with them; never an accepted person. */
  suspend fun discardDraft(contactId: String): Result<Unit>

  /** Edits [contact]'s WhatsApp code; everything else about them is sent back as it is. */
  suspend fun setWhatsAppCode(contact: ContactView, code: String): Result<Unit>

  fun isOnline(): Boolean

  fun origin(): Origin?

  /** Queues [commands] in the outbox and asks for a sync; throws when the store has moved. */
  suspend fun append(commands: List<LedgerCommand>)

  /** Counts a delete still inside its undo window; the returned function ends the count. */
  fun openUndoWindow(): () -> Unit = {}
}

fun AppGraph.contactDetailSource(): ContactDetailSource {
  val graph = this
  return object : ContactDetailSource {
    // The one person the page shows: the loader tickets 165 and 167 reuse.
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun records(contactId: String) =
        graph.current.flatMapLatest { scope ->
          if (scope == null) flowOf(null) else scope.personLedger.observeEdited(contactId)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun summary(contactId: String) =
        graph.current.flatMapLatest { scope ->
          scope?.database?.contactSummaryDao()?.observe(contactId) ?: flowOf(null)
        }

    override val permissions = graph.permissions()

    override fun refusalText(code: String) = graph.errorMessages.text(code)

    override fun account() = graph.current.value?.account

    override fun open(): ContactDetailStore? =
        graph.current.value?.let { scope ->
          object : ContactDetailStore {
            override suspend fun archive(contactId: String, reason: String) =
                scope.repository.archiveContact(contactId, reason)

            override suspend fun discardDraft(contactId: String) =
                scope.repository.discardDraft(contactId)

            override suspend fun setWhatsAppCode(contact: ContactView, code: String) =
                scope.repository.updateContact(
                    contact.id,
                    contact.name,
                    contact.phone,
                    contact.category,
                    contact.note,
                    contact.kind,
                    code,
                )

            override fun isOnline() = scope.isOnline()

            override fun origin() = scope.origin()

            override suspend fun append(commands: List<LedgerCommand>) {
              scope.repository.queueing { scope.outbox.append(commands) }.getOrThrow()
              scope.onQueued()
            }

            override fun openUndoWindow() = scope.repository.openUndoWindow()
          }
        }
  }
}
