package com.sadad.app.export

import com.sadad.app.data.ledger.paymentMovements
import com.sadad.ledger.Cents
import com.sadad.ledger.ContactView
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class MovementKind {
  DEBT,
  PAYMENT,
}

data class StatementRow(
    val id: String,
    val date: Instant,
    val kind: MovementKind,
    val debt: Cents,
    val payment: Cents,
    val balance: Cents,
    val dueDate: String?,
    val note: String,
    val createdBy: String,
)

data class ContactStatement(
    val contact: ContactView,
    val opening: Cents,
    val rows: List<StatementRow>,
    val totalDebt: Cents,
    val totalPaid: Cents,
    val closing: Cents,
)

/** One Movement of a store-wide, by-day Statement; contactName names the Contact it belongs to. */
data class DayMovement(
    val id: String,
    val date: Instant,
    val kind: MovementKind,
    val contactId: String,
    val contactName: String,
    val direction: Direction,
    val debt: Cents,
    val payment: Cents,
    val note: String,
    val createdBy: String,
)

/**
 * One calendar Day of the store's Statement: every Movement, and the totals of the receivable ones
 * alone, as the on-screen Statement adds up its month.
 */
data class DayStatement(
    val date: LocalDate,
    val movements: List<DayMovement>,
    val totalDebt: Cents,
    val totalPaid: Cents,
    val net: Cents,
)

object Statement {
  /**
   * A half-open period: [fromInclusive] and [toExclusive]; null means unbounded. The same
   * convention as `PeriodBounds`, so no caller subtracts a nanosecond to fit an inclusive end. Only
   * visible receivable movements count.
   */
  fun build(
      view: LedgerView,
      contactId: String?,
      fromInclusive: Instant?,
      toExclusive: Instant?,
  ): List<ContactStatement> {
    require(fromInclusive == null || toExclusive == null || fromInclusive <= toExclusive) {
      "from must not be after to"
    }
    val contacts = view.contacts.filter { contactId == null || it.id == contactId }
    val selected = contacts.map { it.id }.toHashSet()
    val own = view.debts.filter { it.contactId in selected }
    // A credit is payable, so it is never a Debt row here: it counts inside its payment's row.
    val debts = own.filter { it.direction == Direction.RECEIVABLE && it.amount > Cents.ZERO }
    val debtIds = debts.map { it.id }.toHashSet()
    val seen = view.payments.filter { !it.reversed && it.debtId in debtIds }
    val movements = HashMap<String, MutableList<StatementRow>>()
    for (debt in debts) {
      movements.getOrPut(debt.contactId) { mutableListOf() } +=
          StatementRow(
              debt.id,
              debt.createdAt,
              MovementKind.DEBT,
              debt.amount,
              Cents.ZERO,
              Cents.ZERO,
              debt.dueDate,
              debt.note,
              debt.createdBy,
          )
    }
    for (payment in paymentMovements(seen, own.associateBy { it.id })) {
      movements.getOrPut(payment.contactId) { mutableListOf() } +=
          StatementRow(
              payment.id,
              payment.createdAt,
              MovementKind.PAYMENT,
              Cents.ZERO,
              payment.amount,
              Cents.ZERO,
              null,
              payment.note,
              payment.createdBy,
          )
    }
    return contacts.map { contact ->
      val sorted = movements[contact.id].orEmpty().sortedWith(compareBy({ it.date }, { it.id }))
      var opening = Cents.ZERO
      var totalDebt = Cents.ZERO
      var totalPaid = Cents.ZERO
      val rows = mutableListOf<StatementRow>()
      var balance = Cents.ZERO
      for (row in sorted) {
        if (fromInclusive != null && row.date < fromInclusive) {
          opening += row.debt - row.payment
          balance = opening
        } else if (toExclusive == null || row.date < toExclusive) {
          balance += row.debt - row.payment
          totalDebt += row.debt
          totalPaid += row.payment
          rows += row.copy(balance = balance)
        }
      }
      ContactStatement(contact, opening, rows, totalDebt, totalPaid, balance)
    }
  }

  /**
   * The store-wide Statement grouped by calendar Day in [zone]: only Days with Movements, days with
   * none left out, each Day's Movements ordered by time then id. Days ascend by date.
   */
  fun buildByDay(
      view: LedgerView,
      contactId: String?,
      fromInclusive: Instant?,
      toExclusive: Instant?,
      zone: ZoneId = ZoneId.systemDefault(),
  ): List<DayStatement> {
    require(fromInclusive == null || toExclusive == null || fromInclusive <= toExclusive) {
      "from must not be after to"
    }
    val contacts = view.contacts.filter { contactId == null || it.id == contactId }
    val byId = contacts.associateBy { it.id }
    val own = view.debts.filter { it.contactId in byId }.associateBy { it.id }
    // A Debt corrected to zero was deleted; a credit counts inside its payment's row.
    val debts = own.values.filter { it.amount > Cents.ZERO && it.origin != DebtOrigin.OVERPAYMENT }
    val seen = view.payments.filter { !it.reversed && it.debtId in own }
    val byDay = sortedMapOf<LocalDate, MutableList<DayMovement>>()
    fun add(movement: DayMovement) {
      if (fromInclusive != null && movement.date < fromInclusive) return
      if (toExclusive != null && movement.date >= toExclusive) return
      val day = movement.date.atZone(zone).toLocalDate()
      byDay.getOrPut(day) { mutableListOf() } += movement
    }
    for (debt in debts) {
      add(
          DayMovement(
              debt.id,
              debt.createdAt,
              MovementKind.DEBT,
              debt.contactId,
              byId.getValue(debt.contactId).name,
              debt.direction,
              debt.amount,
              Cents.ZERO,
              debt.note,
              debt.createdBy,
          ),
      )
    }
    for (payment in paymentMovements(seen, own)) {
      add(
          DayMovement(
              payment.id,
              payment.createdAt,
              MovementKind.PAYMENT,
              payment.contactId,
              byId.getValue(payment.contactId).name,
              payment.direction,
              Cents.ZERO,
              payment.amount,
              payment.note,
              payment.createdBy,
          ),
      )
    }
    return byDay.map { (day, movements) ->
      val sorted = movements.sortedWith(compareBy({ it.date }, { it.id }))
      val counted = sorted.filter { it.direction == Direction.RECEIVABLE }
      val totalDebt = counted.fold(Cents.ZERO) { total, row -> total + row.debt }
      val totalPaid = counted.fold(Cents.ZERO) { total, row -> total + row.payment }
      DayStatement(day, sorted, totalDebt, totalPaid, totalDebt - totalPaid)
    }
  }

  /** True when [fromInclusive]..[toExclusive] is exactly one local calendar Day in [zone]. */
  fun isSingleDay(fromInclusive: Instant?, toExclusive: Instant?, zone: ZoneId): Boolean {
    if (fromInclusive == null || toExclusive == null) return false
    val start = fromInclusive.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
    val end = fromInclusive.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
    return fromInclusive == start && toExclusive == end
  }
}
