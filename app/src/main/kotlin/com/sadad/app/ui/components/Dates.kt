package com.sadad.app.ui.components

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlinx.coroutines.delay

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar-u-nu-latn"))

private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)

/** `dd/MM/yyyy` with Latin digits. */
fun formatDate(date: LocalDate): String = DATE.format(date)

private val DAY_MONTH: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ar-u-nu-latn"))

/** «24 ديسمبر»: the day and Arabic month with Latin digits, no year. */
fun formatDayMonth(date: LocalDate): String = DAY_MONTH.format(date)

/** [formatDayMonth], with the year when it is not [today]'s. */
fun formatDayMonthAndOtherYear(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    if (date.year == today.year) formatDayMonth(date) else "${formatDayMonth(date)} ${date.year}"

/** «2:05 م»: 12-hour time with Latin digits, in the device time zone. */
fun formatTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    TIME_FORMAT.withZone(zone).format(instant)

/**
 * Calls [onDay] now and again at each midnight of [clock], read anew each time, until cancelled.
 */
suspend fun followDays(clock: () -> Clock, onDay: () -> Unit) {
  while (true) {
    onDay()
    val current = clock()
    val now = current.instant().atZone(current.zone)
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(current.zone)
    delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1_000))
  }
}

/** The `yyyy-MM-dd` text the wire and the forms exchange, or null when it is not a valid date. */
fun parseDueDate(text: String): LocalDate? =
    try {
      LocalDate.parse(text.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
    } catch (invalid: DateTimeParseException) {
      null
    }

fun formatDueDate(date: LocalDate): String = date.toString()
