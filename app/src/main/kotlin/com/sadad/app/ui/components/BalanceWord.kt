package com.sadad.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.ledger.Cents

enum class BalanceTone {
  OWES,
  CREDIT,
  SETTLED,
}

/**
 * A balance in the Contact page's words, the one definition every screen shows: owed to the store
 * is «دين» with no sign, held for them «رصيد» with «+», zero «مسدد». [word] and [amount] (null when
 * settled) are what is drawn, [tone] colours the amount and [spoken] is what a screen reader hears.
 */
data class BalanceWordText(
    val word: String,
    val tone: BalanceTone,
    val amount: String?,
    val spoken: String,
) {
  /** [spoken] without the word, for a figure that sits beside its word. */
  val figureSpoken: String
    get() = spoken.removePrefix("$word ")

  /** [spoken] as drawn in a sentence: isolated, or the Arabic page moves «+» after its number. */
  val sentence: String
    get() = spoken.replace(SIGNED, "\u2066$0\u2069")
}

private val SIGNED = Regex("\\+\\S+")

/** [netCents] `> 0` means the person owes the store. */
fun balanceWord(netCents: Long): BalanceWordText {
  if (netCents == 0L) return BalanceWordText("مسدد", BalanceTone.SETTLED, null, "مسدد")
  val owes = netCents > 0
  val word = if (owes) "دين" else "رصيد"
  val size = Cents(Math.abs(netCents))
  val sign = if (owes) "" else "+"
  return BalanceWordText(
      word = word,
      tone = if (owes) BalanceTone.OWES else BalanceTone.CREDIT,
      amount = if (owes) formatShekels(size) else formatSignedAmount(size),
      spoken = "$word $sign${spokenAmount(size)} شيكل",
  )
}

/**
 * The word, neutral, and the amount in its tone's colour: stacked at the end of a person row, or
 * [inline] with the word first. TalkBack hears [BalanceWordText.spoken] as one.
 */
@Composable
fun BalanceWord(text: BalanceWordText, modifier: Modifier = Modifier, inline: Boolean = false) {
  val semantics = modifier.clearAndSetSemantics { contentDescription = text.spoken }
  val amount = text.amount
  val word: @Composable () -> Unit = {
    Text(
        text.word,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )
  }
  val figure: @Composable () -> Unit = {
    if (amount != null) {
      MoneyText(
          amount,
          style = MaterialTheme.typography.titleMedium,
          color = toneColor(text.tone),
      )
    }
  }
  if (inline) {
    Row(
        semantics,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      word()
      figure()
    }
  } else {
    Column(semantics, horizontalAlignment = Alignment.End) {
      word()
      figure()
    }
  }
}

/** «دين» `error`, «رصيد» `tertiary`, «مسدد» `onSurfaceVariant`. */
fun BalanceTone.role(scheme: ColorScheme): Color =
    when (this) {
      BalanceTone.OWES -> scheme.error
      BalanceTone.CREDIT -> scheme.tertiary
      BalanceTone.SETTLED -> scheme.onSurfaceVariant
    }

/** Minus is red (they owe, or a debt); plus is teal (the store holds theirs, or a payment). */
@Composable fun toneColor(tone: BalanceTone): Color = tone.role(MaterialTheme.colorScheme)

/**
 * The 40dp circle at the start of every person and entry row: − on `errorContainer` for a debt or
 * what they owe, + on `tertiaryContainer` for a payment or what the store holds, a check when
 * settled. Decorative; the row's text says it.
 */
@Composable
fun EntrySign(tone: BalanceTone, modifier: Modifier = Modifier) {
  val scheme = MaterialTheme.colorScheme
  val (fill, ink, glyph) =
      when (tone) {
        BalanceTone.OWES ->
            Triple(scheme.errorContainer, scheme.onErrorContainer, R.drawable.ic_sign_minus)
        BalanceTone.CREDIT ->
            Triple(scheme.tertiaryContainer, scheme.onTertiaryContainer, R.drawable.ic_sign_plus)
        BalanceTone.SETTLED ->
            Triple(scheme.surfaceVariant, scheme.onSurfaceVariant, R.drawable.ic_check)
      }
  Box(
      modifier.size(40.dp).background(fill, CircleShape).clearAndSetSemantics {},
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        painterResource(glyph),
        contentDescription = null,
        tint = ink,
        modifier = Modifier.size(24.dp),
    )
  }
}
