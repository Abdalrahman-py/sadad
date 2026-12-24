package com.sadad.app.data.ledger

import com.sadad.app.data.db.Events
import com.sadad.app.data.db.LedgerStore
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.LedgerState
import com.sadad.ledger.ReceiptStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What «الإشعارات» lists: every refused Debt and Payment, with the person it was for. */
@RunWith(RobolectricTestRunner::class)
class RefusedEntryTest : LedgerTestCase() {

  @Test
  fun aRefusedPaymentFindsItsPersonThroughAConfirmedDebt() = runTest {
    confirm(contactCommand(), debtCommand(amount = 10_000))
    val payment = paymentCommand(amount = 6_000)
    refuse("overpayment", payment)

    val entry = refused().single()

    assertEquals("سامي", entry.name)
    assertEquals(CONTACT_ID, entry.contactId)
    assertEquals(RefusedKind.PAYMENT, entry.kind)
    assertEquals(Cents(6_000), entry.amount)
    assertEquals("overpayment", entry.code)
    assertEquals(setOf(payment.operationId), entry.group)
  }

  @Test
  fun aRefusedPaymentFindsItsPersonThroughADebtOnlyInTheOutbox() = runTest {
    confirm(contactCommand())
    val debt = debtCommand(minute = 1)
    // Saved in the same instant: the later save still comes first.
    val payment = paymentCommand(minute = 1).copy(dependsOn = listOf(debt.operationId))
    refuse("dependency_rejected", debt, payment)

    val entries = refused()

    assertEquals(listOf(RefusedKind.PAYMENT, RefusedKind.DEBT), entries.map { it.kind })
    assertEquals(listOf("سامي", "سامي"), entries.map { it.name })
    assertEquals(setOf(debt.operationId, payment.operationId), entries.last().group)
    assertEquals(setOf(payment.operationId), entries.first().group)
  }

  @Test
  fun aRefusedPersonsDebtIsListedUnderTheirName() = runTest {
    val person = contactCommand(name = "منى")
    val debt = debtCommand().copy(dependsOn = listOf(person.operationId))
    refuse("contact_limit_reached", person, debt)

    val entry = refused().single()

    assertEquals("منى", entry.name)
    assertEquals(CONTACT_ID, entry.contactId)
  }

  @Test
  fun anEntryWhosePersonIsGoneIsStillListed() = runTest {
    refuse("debt_unavailable", paymentCommand(amount = 700))

    val entry = refused().single()

    assertNull(entry.name)
    assertNull(entry.contactId)
    assertEquals(Cents(700), entry.amount)
  }

  @Test
  fun anArchivedPersonIsNamedButHasNoPageToOpen() = runTest {
    confirm(
        contactCommand(),
        Commands.contactArchive(
            Events.origin,
            Events.at(1),
            CONTACT_ID,
            1,
            "سلة",
            entityId = CONTACT_ID,
        ),
    )
    refuse("contact_unavailable", debtCommand())

    val entry = refused().single()

    assertEquals("سامي", entry.name)
    assertNull(entry.contactId)
  }

  @Test
  fun theCreditPartOfARefusedPaymentIsNotCalledADebt() = runTest {
    confirm(contactCommand())
    val credit =
        Commands.debtCreate(
            Events.origin,
            Events.at(1),
            contactId = CONTACT_ID,
            direction = Direction.PAYABLE,
            amount = Cents(500),
            debtOrigin = DebtOrigin.OVERPAYMENT,
        )
    refuse("invalid_money", credit)

    assertEquals(RefusedKind.CREDIT, refused().single().kind)
  }

  @Test
  fun onlyRefusedDebtsAndPaymentsAreListed() = runTest {
    refuse("duplicate_phone", contactCommand(name = "ليلى", id = OTHER_CONTACT_ID))
    outbox.append(listOf(contactCommand(), debtCommand()))
    outbox.hold(listOf(debtCommand(id = OTHER_DEBT_ID)))

    assertTrue(refused().isEmpty())
  }

  @Test
  fun anEntryThisPhoneCanNeverSendIsListedWithoutAServerCode() = runTest {
    val debt = debtCommand()
    outbox.append(listOf(debt))
    outbox.markUnsendable(listOf(debt.operationId))

    assertNull(refused().single().code)
  }

  @Test
  fun anEntryCannotGoWhileAPaymentOnItStillWaits() = runTest {
    val debt = debtCommand()
    val payment = paymentCommand().copy(dependsOn = listOf(debt.operationId))
    outbox.append(listOf(debt, payment))
    outbox.settle(listOf(receiptOf(debt, ReceiptStatus.REJECTED, "invalid_money")))

    assertNull(refused().single().group)
    assertEquals(DismissResult.Blocked(payment.operationId), outbox.dismiss(debt.operationId))
    assertEquals(2, outbox.snapshot().size)
  }

  private suspend fun refused(): List<RefusedEntry> =
      PersonLedger(LedgerStore(db), outbox, session).refused().first()

  private suspend fun refuse(code: String, vararg commands: LedgerCommand) {
    outbox.append(commands.toList())
    outbox.settle(commands.map { receiptOf(it, ReceiptStatus.REJECTED, code) })
  }

  private suspend fun confirm(vararg commands: LedgerCommand) {
    val page = Events.page(commands.mapIndexed { index, it -> Events.accepted(it, index + 1L) })
    LedgerStore(db).persist(LedgerState.EMPTY, LedgerState.EMPTY.apply(page), page)
  }
}
