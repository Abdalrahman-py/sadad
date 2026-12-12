package com.sadad.app.data.ledger

import com.sadad.app.data.db.Events
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.LedgerState
import com.sadad.ledger.LedgerView
import com.sadad.ledger.PaymentMethod
import com.sadad.ledger.view
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentGroupsTest {
  private val start = Instant.parse("2026-10-01T09:00:00Z")
  private val at = start.plusSeconds(60)
  private val contact = Commands.contactCreate(Events.origin, start, "سامي")

  private fun debt(cents: Long, direction: Direction) =
      Commands.debtCreate(Events.origin, start, contact.entityId, direction, Cents(cents))

  private fun credit(cents: Long) =
      Commands.debtCreate(
          Events.origin,
          at,
          contact.entityId,
          Direction.PAYABLE,
          Cents(cents),
          "دفع مقدمًا",
          debtOrigin = DebtOrigin.OVERPAYMENT,
      )

  private fun pay(debtId: String, cents: Long) =
      Commands.paymentCreate(Events.origin, at, debtId, Cents(cents), PaymentMethod.CASH)

  /** [byOther] commands are saved by a second user of the store. */
  private fun view(
      vararg commands: LedgerCommand,
      byOther: Set<LedgerCommand> = emptySet(),
  ): LedgerView =
      LedgerState.EMPTY.apply(
              Events.page(
                  commands.mapIndexed { i, command ->
                    val event = Events.accepted(command, i + 1L)
                    if (command in byOther) event.copy(userId = "other-user") else event
                  }
              )
          )
          .view(emptyList(), emptySet(), Events.INSTALLATION_ID, "أحمد")

  private fun movements(view: LedgerView) =
      paymentMovements(view.payments, view.debts.associateBy { it.id })

  @Test
  fun aPaymentAndTheCreditItLeftAreOneMovement() {
    val owed = debt(20000, Direction.RECEIVABLE)
    val part = pay(owed.entityId, 20000)
    val left = credit(10000)

    val payment = movements(view(contact, owed, part, left)).single()

    assertEquals(part.entityId, payment.id)
    assertEquals(left.entityId, payment.credit?.id)
    assertEquals(Cents(20000), payment.settled)
    assertEquals(Cents(30000), payment.amount)
  }

  @Test
  fun aCreditSavedByAnotherUserAtTheSameInstantIsItsOwnPaymentNotLost() {
    val owed = debt(20000, Direction.RECEIVABLE)
    val part = pay(owed.entityId, 20000)
    val left = credit(10000)

    val all = movements(view(contact, owed, part, left, byOther = setOf(left)))

    assertEquals(listOf(part.entityId, left.entityId), all.map { it.id })
    assertNull(all[0].credit)
    assertEquals(left.entityId, all[1].credit?.id)
  }

  @Test
  fun aPaymentToASupplierNeverClaimsACredit() {
    val owing = debt(20000, Direction.PAYABLE)
    val part = pay(owing.entityId, 20000)
    val left = credit(10000)

    val all = movements(view(contact, owing, part, left))

    assertEquals(Direction.PAYABLE, all[0].direction)
    assertNull(all[0].credit)
    assertEquals(left.entityId, all[1].id)
  }

  @Test
  fun aPaymentOnAZeroBalanceIsCreditOnly() {
    val left = credit(30000)

    val payment = movements(view(contact, left)).single()

    assertEquals(left.entityId, payment.id)
    assertEquals(emptyList<Any>(), payment.parts)
    assertNull(payment.method)
    assertEquals(Direction.RECEIVABLE, payment.direction)
    assertEquals("دفع مقدمًا", payment.note)
    assertEquals(Cents.ZERO, payment.settled)
    assertEquals(Cents(30000), payment.amount)
  }
}
