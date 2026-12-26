package com.sadad.app.feature.home

import com.sadad.ledger.Cents
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import java.time.LocalDate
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
    val owedToStore: Cents,
    val storeOwes: Cents,
    val followUps: List<HomeFollowUp>,
    val empty: Boolean,
)

/**
 * The whole-view derivation itself, the independent reference the Room-query tests (tickets 162,
 * 160) and the person summary test compare against.
 */
fun homeUiState(
    view: LedgerView,
    today: LocalDate,
): HomeReferenceState {
  var owed = Cents.ZERO
  var owes = Cents.ZERO
  val nets =
      view.contacts.associate { contact ->
        val net = view.net(contact.id)
        if (net > Cents.ZERO) owed += net else if (net < Cents.ZERO) owes += Cents(-net.value)
        contact.id to net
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
      owedToStore = owed,
      storeOwes = owes,
      followUps = chasing,
      empty = view.contacts.isEmpty() && view.debts.isEmpty() && view.payments.isEmpty(),
  )
}

private val referenceFollowUpOrder: Comparator<HomeFollowUp> =
    compareByDescending<HomeFollowUp> { it.lateDays ?: 0 }
        .thenByDescending { it.amount.value }
        .thenBy { it.name }
