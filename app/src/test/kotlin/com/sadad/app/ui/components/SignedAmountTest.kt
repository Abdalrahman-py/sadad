package com.sadad.app.ui.components

import com.sadad.ledger.Cents
import org.junit.Assert.assertEquals
import org.junit.Test

class SignedAmountTest {
  @Test
  fun theSignFollowsWhatTheStoreOwes() {
    assertEquals("₪ −250", formatSignedAmount(Cents(-25_000)))
    assertEquals("₪ +250", formatSignedAmount(Cents(25_000)))
  }

  @Test
  fun zeroCarriesNoSign() {
    assertEquals("₪ 0", formatSignedAmount(Cents.ZERO))
  }

  @Test
  fun theSignTouchesTheDigitsNotTheShekel() {
    assertEquals("₪ −1,234.5", formatSignedAmount(Cents(-123_450)))
    assertEquals("₪ +0.05", formatSignedAmount(Cents(5)))
  }

  @Test
  fun aBalanceTheyOweIsRedMinusAndOneTheStoreHoldsIsTealPlus() {
    val owes = balanceSign(25_000)
    assertEquals("₪ −250", owes.amount)
    assertEquals(BalanceTone.OWES, owes.tone)

    val owed = balanceSign(-25_000)
    assertEquals("₪ +250", owed.amount)
    assertEquals(BalanceTone.CREDIT, owed.tone)
  }

  @Test
  fun aSettledBalanceStaysSettled() {
    val settled = balanceSign(0)
    assertEquals(BalanceTone.SETTLED, settled.tone)
    assertEquals(null, settled.amount)
    assertEquals("مسدد", settled.spoken)
  }
}
