package com.sadad.app.ui.components

import com.sadad.ledger.Cents
import org.junit.Assert.assertEquals
import org.junit.Test

class SignedAmountTest {
  private data class Case(val what: String, val x: Cents, val default: String, val flipped: String)

  @Test
  fun theSignTableCoversCustomersSuppliersDebtPaymentAndBalanceInBothSettings() {
    val table =
        listOf(
            Case("customer Debt", Cents(-25_000), "₪ −250", "₪ +250"),
            Case("customer Payment", Cents(25_000), "₪ +250", "₪ −250"),
            Case("supplier Debt", Cents(25_000), "₪ +250", "₪ −250"),
            Case("supplier payment", Cents(-25_000), "₪ −250", "₪ +250"),
            // Balance: stored net > 0 means they owe the store, so x (store owes them) = -net.
            Case("balance owed to the store", Cents(-25_000), "₪ −250", "₪ +250"),
            Case("balance owed by the store", Cents(25_000), "₪ +250", "₪ −250"),
        )
    for (row in table) {
      assertEquals(
          row.what + " default",
          row.default,
          formatSignedAmount(row.x, SignChoice.DEFAULT),
      )
      assertEquals(
          row.what + " flipped",
          row.flipped,
          formatSignedAmount(row.x, SignChoice.FLIPPED),
      )
    }
  }

  @Test
  fun zeroCarriesNoSign() {
    assertEquals("₪ 0", formatSignedAmount(Cents.ZERO, SignChoice.DEFAULT))
    assertEquals("₪ 0", formatSignedAmount(Cents.ZERO, SignChoice.FLIPPED))
  }

  @Test
  fun theSignTouchesTheDigitsNotTheShekel() {
    assertEquals("₪ −1,234.5", formatSignedAmount(Cents(-123_450), SignChoice.DEFAULT))
    assertEquals("₪ +0.05", formatSignedAmount(Cents(5), SignChoice.DEFAULT))
  }

  @Test
  fun theBalanceSignReplacesTheWordAndKeepsItsTone() {
    val owes = balanceSign(25_000, SignChoice.DEFAULT)
    assertEquals("₪ −250", owes.amount)
    assertEquals(BalanceTone.OWES, owes.tone)
    val owesFlipped = balanceSign(25_000, SignChoice.FLIPPED)
    assertEquals("₪ +250", owesFlipped.amount)
    assertEquals(BalanceTone.OWES, owesFlipped.tone)

    val owed = balanceSign(-25_000, SignChoice.DEFAULT)
    assertEquals("₪ +250", owed.amount)
    assertEquals(BalanceTone.CREDIT, owed.tone)
    val owedFlipped = balanceSign(-25_000, SignChoice.FLIPPED)
    assertEquals("₪ −250", owedFlipped.amount)
    assertEquals(BalanceTone.CREDIT, owedFlipped.tone)
  }

  @Test
  fun aSettledBalanceStaysSettledInBothSettings() {
    for (sign in SignChoice.entries) {
      val settled = balanceSign(0, sign)
      assertEquals(BalanceTone.SETTLED, settled.tone)
      assertEquals(null, settled.amount)
      assertEquals("مسدد", settled.spoken)
    }
  }
}
