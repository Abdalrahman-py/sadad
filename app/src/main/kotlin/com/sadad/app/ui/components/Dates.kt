package com.sadad.app.ui.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar-u-nu-latn"))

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

/** The `yyyy-MM-dd` text the wire and the forms exchange, or null when it is not a valid date. */
fun parseDueDate(text: String): LocalDate? =
    try {
      LocalDate.parse(text.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
    } catch (invalid: DateTimeParseException) {
      null
    }

fun formatDueDate(date: LocalDate): String = date.toString()
