package com.sadad.app.data.ledger

import com.sadad.ledger.Cents
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.DebtView
import com.sadad.ledger.Direction
import com.sadad.ledger.PaymentMethod
import com.sadad.ledger.PaymentView
import java.time.Instant

private data class PaymentKey(
    val contactId: String,
    val at: Instant,
    val direction: Direction,
    val method: PaymentMethod,
    val note: String,
    val author: String,
)

private data class CreditKey(val contactId: String, val at: Instant, val author: String)

/** Both payment flows stamp every allocation from one save with the same exact instant. */
private fun paymentGroups(
    payments: List<PaymentView>,
    debts: Map<String, DebtView>,
): Collection<List<PaymentView>> =
    payments
        .groupBy {
          PaymentKey(
              it.contactId,
              it.createdAt,
              debts.getValue(it.debtId).direction,
              it.method,
              it.note,
              it.createdBy,
          )
        }
        .values

/**
 * One Payment as the owner sees it: its [parts], plus the [credit] it left. A Payment made when
 * nothing was owed is credit only: no parts, so no [method].
 */
internal class PaymentMovement(
    val id: String,
    val contactId: String,
    val createdAt: Instant,
    val createdBy: String,
    val direction: Direction,
    val method: PaymentMethod?,
    val note: String,
    val parts: List<PaymentView>,
    val credit: DebtView?,
) {
  val settled: Cents = parts.fold(Cents.ZERO) { total, part -> total + part.amount }
  val amount: Cents = settled + (credit?.amount ?: Cents.ZERO)
  val pending: Boolean = parts.any { it.pending } || credit?.pending == true
}

/**
 * Every Payment among [payments], with the credit Debt from [debts] each one left. Quick Add writes
 * a receivable payment's parts and its credit at one instant by one author; that is how they pair.
 * A credit no payment claims was a payment on a zero balance. Callers skip overpayment Debts.
 */
internal fun paymentMovements(
    payments: List<PaymentView>,
    debts: Map<String, DebtView>,
): List<PaymentMovement> {
  val credits =
      debts.values
          .filter { it.origin == DebtOrigin.OVERPAYMENT && it.amount > Cents.ZERO }
          .associateByTo(HashMap()) { CreditKey(it.contactId, it.createdAt, it.createdBy) }
  val paid =
      paymentGroups(payments, debts).map { parts ->
        val first = parts.first()
        val direction = debts.getValue(first.debtId).direction
        val credit =
            if (direction == Direction.RECEIVABLE) {
              credits.remove(CreditKey(first.contactId, first.createdAt, first.createdBy))
            } else {
              null
            }
        PaymentMovement(
            first.id,
            first.contactId,
            first.createdAt,
            first.createdBy,
            direction,
            first.method,
            first.note,
            parts,
            credit,
        )
      }
  return paid +
      credits.values.map { credit ->
        PaymentMovement(
            credit.id,
            credit.contactId,
            credit.createdAt,
            credit.createdBy,
            Direction.RECEIVABLE,
            null,
            credit.note,
            emptyList(),
            credit,
        )
      }
}
