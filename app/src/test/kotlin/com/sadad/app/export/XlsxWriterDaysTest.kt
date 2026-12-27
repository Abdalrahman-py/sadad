package com.sadad.app.export

import com.sadad.app.data.db.Events
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.PaymentMethod
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class XlsxWriterDaysTest {
  private val zone: ZoneId = ZoneId.of("Asia/Gaza")
  private val oct17 = LocalDate.of(2026, 10, 17)
  private val oct19 = LocalDate.of(2026, 10, 19)

  private fun local(date: LocalDate, hour: Int, minute: Int = 0): Instant =
      date.atStartOfDay(zone).toInstant().plusSeconds(hour * 3600L + minute * 60L)

  private fun daysFor(vararg commands: LedgerCommand): List<DayStatement> =
      Statement.buildByDay(exportView(*commands), null, null, null, zone)

  private fun sheetNames(entries: Map<String, String>): List<String> {
    val sheets = xml(entries.getValue("xl/workbook.xml")).getElementsByTagName("sheet")
    return (0 until sheets.length).map { (sheets.item(it) as Element).getAttribute("name") }
  }

  @Test
  fun aStoreExportOpensOnASummaryThenOneSheetPerDayWithMovements() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            local(oct17, 8),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val laila =
        Commands.contactCreate(
            Events.origin,
            local(oct17, 8),
            "ليلى",
            entityId = "00000000-0000-4000-8000-000000000002",
        )
    val samiDebt =
        Commands.debtCreate(
            Events.origin,
            local(oct17, 9, 15),
            sami.entityId,
            Direction.RECEIVABLE,
            Cents(10000),
            "خبز",
            entityId = "00000000-0000-4000-8000-000000000011",
        )
    val samiPayment =
        Commands.paymentCreate(
            Events.origin,
            local(oct17, 11, 30),
            samiDebt.entityId,
            Cents(3000),
            PaymentMethod.CASH,
            "نقدًا",
            entityId = "00000000-0000-4000-8000-000000000101",
        )
    // No movements on the 18th: the day is skipped.
    val lailaDebt =
        Commands.debtCreate(
            Events.origin,
            local(oct19, 10, 0),
            laila.entityId,
            Direction.RECEIVABLE,
            Cents(5000),
            "حليب",
            entityId = "00000000-0000-4000-8000-000000000012",
        )
    val out = ByteArrayOutputStream()
    XlsxWriter(testLabels())
        .writeDays(
            daysFor(sami, laila, samiDebt, samiPayment, lailaDebt),
            "متجر",
            "مالك",
            "أكتوبر",
            false,
            out,
            zone = zone,
        )
    val entries = unzip(out.toByteArray())

    assertEquals(listOf("الملخص", "2026-10-17", "2026-10-19"), sheetNames(entries))
    assertEquals(3, entries.keys.count { it.startsWith("xl/worksheets/sheet") })

    val summary = xml(entries.getValue("xl/worksheets/sheet1.xml"))
    val summaryText = summary.documentElement.textContent
    assertTrue(summaryText.contains("2026-10-17"))
    assertTrue(summaryText.contains("2026-10-19"))
    assertTrue("summary carries the day's debts", summaryText.contains("100.00"))
    assertTrue("summary carries the day's net", summaryText.contains("70.00"))
    assertTrue(summaryText.contains("50.00"))

    val day = xml(entries.getValue("xl/worksheets/sheet2.xml"))
    val dayText = day.documentElement.textContent
    assertTrue("time column", dayText.contains("9:15 ص"))
    assertTrue("contact name", dayText.contains("سامي"))
    assertTrue("debt label", dayText.contains("دين"))
    assertTrue("payment label", dayText.contains("دفعة"))
    assertTrue("amount", dayText.contains("100.00"))
    assertTrue("payment amount", dayText.contains("30.00"))
    assertTrue("note", dayText.contains("خبز"))
    assertTrue("recorded by", dayText.contains("سجّلها"))

    val secondDay = xml(entries.getValue("xl/worksheets/sheet3.xml"))
    assertTrue(secondDay.documentElement.textContent.contains("ليلى"))
    assertTrue(secondDay.documentElement.textContent.contains("حليب"))
    entries.values.forEach { xml(it) }
  }

  @Test
  fun aOneDayExportHasOnlyThatDaysSheet() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            local(oct17, 8),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val debt =
        Commands.debtCreate(
            Events.origin,
            local(oct17, 9, 15),
            sami.entityId,
            Direction.RECEIVABLE,
            Cents(2500),
            "خبز",
            entityId = "00000000-0000-4000-8000-000000000011",
        )
    val days =
        Statement.buildByDay(
            exportView(sami, debt),
            null,
            oct17.atStartOfDay(zone).toInstant(),
            oct17.plusDays(1).atStartOfDay(zone).toInstant(),
            zone,
        )
    val out = ByteArrayOutputStream()
    XlsxWriter(testLabels()).writeDays(days, "متجر", "مالك", "اليوم", true, out)
    val entries = unzip(out.toByteArray())

    assertEquals(listOf("2026-10-17"), sheetNames(entries))
    assertEquals(false, entries.containsKey("xl/worksheets/sheet2.xml"))
    val day = entries.getValue("xl/worksheets/sheet1.xml")
    assertTrue(day.contains("سامي"))
    assertTrue(day.contains("25.00"))
    entries.values.forEach { xml(it) }
  }
}
