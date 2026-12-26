package com.sadad.app.ui

import com.sadad.app.ui.components.BalanceTone
import com.sadad.app.ui.components.balanceWord
import com.sadad.app.ui.components.formatShekels
import com.sadad.app.ui.components.role
import com.sadad.app.ui.theme.SadadDarkColors
import com.sadad.app.ui.theme.SadadLightColors
import com.sadad.ledger.Cents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceWordTest {
  @Test
  fun aPositiveNetIsWhatThePersonOwesTheStore() {
    val word = balanceWord(25_000)
    assertEquals("دين", word.word)
    assertEquals(BalanceTone.OWES, word.tone)
    assertEquals("₪ 250", word.amount)
  }

  @Test
  fun aNegativeNetIsTheirCredit() {
    val word = balanceWord(-25_000)
    assertEquals("رصيد", word.word)
    assertEquals(BalanceTone.CREDIT, word.tone)
    assertEquals("₪ +250", word.amount)
  }

  @Test
  fun zeroIsSettledWithNoAmount() {
    val word = balanceWord(0)
    assertEquals("مسدد", word.word)
    assertEquals(BalanceTone.SETTLED, word.tone)
    assertNull(word.amount)
    assertEquals("مسدد", word.spoken)
  }

  @Test
  fun theSpokenTextNamesTheShekelAndNeverSaysMinus() {
    val owes = balanceWord(25_000).spoken
    val credit = balanceWord(-25_000).spoken
    assertEquals("دين 250 شيكل", owes)
    assertEquals("رصيد +250 شيكل", credit)
    for (spoken in listOf(owes, credit)) {
      assertFalse(spoken, spoken.contains('-') || spoken.contains('−'))
      assertTrue(spoken, spoken.contains("شيكل"))
    }
  }

  @Test
  fun aSentenceKeepsThePlusWithItsNumberOnTheArabicPage() {
    assertEquals("رصيد \u2066+250\u2069 شيكل", balanceWord(-25_000).sentence)
    assertEquals("دين 250 شيكل", balanceWord(25_000).sentence)
  }

  @Test
  fun theFigureAloneIsSpokenWithoutTheWord() {
    assertEquals("+250 شيكل", balanceWord(-25_000).figureSpoken)
    assertEquals("250 شيكل", balanceWord(25_000).figureSpoken)
  }

  @Test
  fun theMoneyFormatPutsTheShekelFirstAndTrimsOnlyTrailingZeros() {
    assertEquals("₪ 1,234.5", formatShekels(Cents(123_450)))
    assertEquals("₪ 0.05", formatShekels(Cents(5)))
    assertEquals("₪ 1,000,000", formatShekels(Cents(100_000_000)))
  }

  @Test
  fun eachBalanceWordTakesItsSchemeRole() {
    for (scheme in listOf(SadadLightColors, SadadDarkColors)) {
      assertEquals(scheme.error, balanceWord(25_000).tone.role(scheme))
      assertEquals(scheme.tertiary, balanceWord(-25_000).tone.role(scheme))
      assertEquals(scheme.onSurfaceVariant, balanceWord(0).tone.role(scheme))
    }
  }
}
