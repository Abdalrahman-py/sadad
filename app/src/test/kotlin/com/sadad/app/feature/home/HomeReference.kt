package com.sadad.app.feature.home

import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** One person the old «تحتاج متابعة» chased: what they owe, and how late (null: due today). */
data class HomeFollowUp(
    val contactId: String,
    val name: String,
    val lateDays: Int?,
    val amount: Cents,
    val phone: String = "",
    val whatsappCode: String = "970",
)

/** What the summary queries must agree with, derived in memory from a whole view. */
data class HomeReferenceState(
    val month: YearMonth,
    val owedToStore: Cents,
    val storeOwes: Cents,
    val monthDebts: Cents,
    val monthPayments: Cents,
    val monthPaymentsCount: Int,
    val followUps: List<HomeFollowUp>,
    val followUpCount: Int,
    val empty: Boolean,
)

/** The five rows the old follow-up list drew. */
const val FOLLOW_UP_ROWS: Int = 5

/**
 * The whole-view derivation itself, the independent reference the Room-query tests (tickets 162,
 * 160) and the person summary test compare against. Home left these figures in ticket 241; the
 *      summary queries stay, so the reference stays with them.
 */
fun homeUiState(
    view: LedgerView,
    month: YearMonth,
    zone: ZoneId,
    today: LocalDate,
): HomeReferenceState {
  val start = month.atDay(1).atStartOfDay(zone).toInstant()
  val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant()
  fun inMonth(at: Instant) = !at.isBefore(start) && at.isBefore(end)

  var owed = Cents.ZERO
  var owes = Cents.ZERO
  val nets =
      view.contacts.associate { contact ->
        val net = view.net(contact.id)
        if (net > Cents.ZERO) owed += net else if (net < Cents.ZERO) owes += Cents(-net.value)
        contact.id to net
      }

  val receivable = view.debts.filter { it.direction == Direction.RECEIVABLE }
  val receivableIds = receivable.mapTo(HashSet()) { it.id }
  var monthDebts = Cents.ZERO
  for (debt in receivable) if (inMonth(debt.createdAt)) monthDebts += debt.amount
  var monthPayments = Cents.ZERO
  var monthPaymentsCount = 0
  for (payment in view.payments) {
    if (payment.reversed || payment.debtId !in receivableIds || !inMonth(payment.createdAt))
        continue
    monthPayments += payment.amount
    monthPaymentsCount++
  }

  val chasing = buildList {
    for (contact in view.contacts) {
      val net = nets[contact.id] ?: Cents.ZERO
      if (net <= Cents.ZERO) continue
      var late: Int? = null
      var dueToday = false
      for (debt in view.debtsOf(contact.id)) {
        if (debt.direction != Direction.RECEIVABLE || debt.remaining <= Cents.ZERO) continue
        val due = debt.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (due == null) continue
        val days = ChronoUnit.DAYS.between(due, today).toInt()
        when {
          days > 0 -> late = maxOf(late ?: 0, days)
          days == 0 -> dueToday = true
        }
      }
      when {
        late != null ->
            add(
                HomeFollowUp(
                    contact.id,
                    contact.name,
                    late,
                    net,
                    contact.phone,
                    contact.whatsappCode,
                )
            )
        dueToday ->
            add(
                HomeFollowUp(
                    contact.id,
                    contact.name,
                    null,
                    net,
                    contact.phone,
                    contact.whatsappCode,
                )
            )
      }
    }
  }
      .sortedWith(referenceFollowUpOrder)

  return HomeReferenceState(
      month = month,
      owedToStore = owed,
      storeOwes = owes,
      monthDebts = monthDebts,
      monthPayments = monthPayments,
      monthPaymentsCount = monthPaymentsCount,
      followUps = chasing.take(FOLLOW_UP_ROWS),
      followUpCount = chasing.size,
      empty = view.contacts.isEmpty() && view.debts.isEmpty() && view.payments.isEmpty(),
  )
}

private val referenceFollowUpOrder: Comparator<HomeFollowUp> =
    compareByDescending<HomeFollowUp> { it.lateDays ?: 0 }
        .thenByDescending { it.amount.value }
        .thenBy { it.name }
