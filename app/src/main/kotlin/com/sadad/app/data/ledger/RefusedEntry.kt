package com.sadad.app.data.ledger

import com.sadad.app.data.db.LedgerStore
import com.sadad.ledger.Cents
import com.sadad.ledger.ContactCreate
import com.sadad.ledger.DebtCreate
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.PaymentCreate
import com.sadad.ledger.WorkingSetIds
import java.time.Instant

enum class RefusedKind {
  DEBT,
  /** What a payment left over the Debts: the owner typed a payment, not a Debt. */
  CREDIT,
  PAYMENT,
}

/** One Debt or Payment that was not accepted: in no balance, kept until the owner dismisses it. */
data class RefusedEntry(
    val operationId: String,
    val kind: RefusedKind,
    val amount: Cents,
    val createdAt: Instant,
    /** The server's error code; null when this phone can never send the entry. */
    val code: String?,
    /** Null when nothing on this phone names the person any more. */
    val name: String?,
    /** The person whose page opens; null when they have none: archived, deleted or unknown. */
    val contactId: String?,
    /** What goes when it is dismissed, itself included; null while one of them still waits. */
    val group: Set<String>?,
)

/** The refused entries among [rows], newest first; Room is read only for the people they name. */
internal suspend fun refusedEntries(
    rows: List<OutboxRow>,
    store: LedgerStore,
): List<RefusedEntry> {
  val refused = rows.filter { it.isRefusedEntry }
  if (refused.isEmpty()) return emptyList()
  val newPeople = HashMap<String, String>()
  val debtOwners = HashMap<String, String>()
  for (row in rows) {
    when (val payload = row.command.payload()) {
      is ContactCreate -> newPeople[row.entityId] = payload.name
      is DebtCreate -> debtOwners[row.entityId] = payload.contactId
      else -> Unit
    }
  }
  val payments = refused.mapNotNull { it.command.payload() as? PaymentCreate }
  val stored =
      store.loadWorkingSet(
          WorkingSetIds(
              contacts = debtOwners.values.toSet(),
              debts = payments.mapTo(HashSet()) { it.debtId },
          )
      )
  val waiting = rows.filterNot { it.isDismissible }.mapTo(HashSet()) { it.operationId }

  fun entry(row: OutboxRow, kind: RefusedKind, amount: Cents, owner: String?): RefusedEntry {
    val contact = owner?.let { stored.contacts[it] }
    val newName = owner?.let { newPeople[it] }
    return RefusedEntry(
        operationId = row.operationId,
        kind = kind,
        amount = amount,
        createdAt = row.createdAt,
        code =
            if (row.state == OutboxState.UNSENDABLE) null
            else row.code ?: "temporary_service_failure",
        name = contact?.name ?: newName,
        contactId = owner.takeIf { if (contact != null) !contact.archived else newName != null },
        group =
            withDependents(rows, row.operationId).takeIf { group -> group.none { it in waiting } },
    )
  }
  return refused
      .mapNotNull { row ->
        when (val payload = row.command.payload()) {
          is DebtCreate ->
              entry(
                  row,
                  if (payload.origin == DebtOrigin.OVERPAYMENT) RefusedKind.CREDIT
                  else RefusedKind.DEBT,
                  payload.amountCents,
                  payload.contactId,
              )
          is PaymentCreate ->
              entry(
                  row,
                  RefusedKind.PAYMENT,
                  payload.amountCents,
                  stored.debts[payload.debtId]?.contactId ?: debtOwners[payload.debtId],
              )
          else -> null
        }
      }
      // The outbox's own order: a save's Debt and Payment can share one instant.
      .asReversed()
}
