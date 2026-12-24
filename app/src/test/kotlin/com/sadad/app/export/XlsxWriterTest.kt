package com.sadad.app.export

import com.sadad.app.data.db.Events
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.PaymentMethod
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class XlsxWriterTest {
  private val zone: ZoneId = ZoneId.of("Asia/Gaza")
  private val at = Instant.parse("2026-10-01T09:00:00Z")

  private fun days(vararg commands: LedgerCommand) =
      Statement.buildByDay(exportView(*commands), null, null, null, zone)

  @Test
  fun everySheetIsRightToLeftAndFilterableWithExactNumericMoney() {
    val contact = Commands.contactCreate(Events.origin, at, "سامي <و> \"أخوه\"")
    val debt =
        Commands.debtCreate(
            Events.origin,
            at,
            contact.entityId,
            Direction.RECEIVABLE,
            Cents(12345),
            "<وصف> & تفصيل",
        )
    val out = ByteArrayOutputStream()
    XlsxWriter(testLabels())
        .writeDays(days(contact, debt), "متجر", "مالك", "أكتوبر", false, out, zone)
    val entries = unzip(out.toByteArray())
    for (index in 1..2) {
      val sheet = xml(entries.getValue("xl/worksheets/sheet$index.xml"))
      assertEquals(
          "1",
          (sheet.getElementsByTagName("sheetView").item(0) as Element).getAttribute("rightToLeft"),
      )
      assertEquals(1, sheet.getElementsByTagName("autoFilter").length)
    }
    val day = xml(entries.getValue("xl/worksheets/sheet2.xml"))
    val cells = day.getElementsByTagName("c")
    assertTrue(
        (0 until cells.length).any {
          val cell = cells.item(it) as Element
          cell.getAttribute("t") == "n" && cell.textContent == "123.45"
        }
    )
    assertTrue(day.documentElement.textContent.contains("<وصف> & تفصيل"))
    assertTrue(day.documentElement.textContent.contains("سامي <و> \"أخوه\""))
    assertTrue(entries.containsKey("[Content_Types].xml"))
    entries.values.forEach { xml(it) }
  }

  @Test
  fun aSuppliersRowsSayWhatTheyAre() {
    val supplier = Commands.contactCreate(Events.origin, at, "مخبز", kind = ContactKind.SUPPLIER)
    val debt =
        Commands.debtCreate(Events.origin, at, supplier.entityId, Direction.PAYABLE, Cents(9_000))
    val paid =
        Commands.paymentCreate(
            Events.origin,
            at.plusSeconds(60),
            debt.entityId,
            Cents(2_500),
            PaymentMethod.CASH,
        )
    val out = ByteArrayOutputStream()
    XlsxWriter(testLabels())
        .writeDays(days(supplier, debt, paid), "متجر", "مالك", "أكتوبر", false, out, zone)
    val entries = unzip(out.toByteArray())
    val day = xml(entries.getValue("xl/worksheets/sheet2.xml")).documentElement.textContent
    assertTrue(day, day.contains("بضاعة بالدين90.00"))
    assertTrue(day, day.contains("دفع للمورد25.00"))
    val summary = entries.getValue("xl/worksheets/sheet1.xml")
    assertFalse("the totals are the customers'", summary.contains("90.00"))
  }

  @Test
  fun doesNotCloseTheCallersStreamAndSerializesLargeCentsExactly() {
    val contact = Commands.contactCreate(Events.origin, at, "زبون")
    val debt =
        Commands.debtCreate(
            Events.origin,
            at,
            contact.entityId,
            Direction.RECEIVABLE,
            Cents.MAX_WIRE,
        )
    var closed = false
    val out =
        object : ByteArrayOutputStream() {
          override fun close() {
            closed = true
          }
        }
    XlsxWriter(testLabels()).writeDays(days(contact, debt), "", "", "", true, out, zone)
    assertFalse(closed)
    assertTrue(
        unzip(out.toByteArray()).getValue("xl/worksheets/sheet1.xml").contains("90071992547409.91")
    )
  }
}

internal fun unzip(bytes: ByteArray): Map<String, String> =
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
      buildMap {
        while (true) {
          val entry = zip.nextEntry ?: break
          put(entry.name, zip.readBytes().toString(Charsets.UTF_8))
        }
      }
    }

internal fun xml(text: String): Document =
    DocumentBuilderFactory.newInstance()
        .apply {
          setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        .newDocumentBuilder()
        .parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))

internal fun testLabels(): ExportLabels = ExportLabels { key ->
  when (key) {
    ExportLabel.DATE -> "التاريخ"
    ExportLabel.MOVEMENT -> "الحركة"
    ExportLabel.DEBT_COLUMN -> "دين ₪"
    ExportLabel.PAYMENT_COLUMN -> "دفعة ₪"
    ExportLabel.BALANCE_COLUMN -> "الرصيد ₪"
    ExportLabel.DUE_DATE -> "الاستحقاق"
    ExportLabel.DESCRIPTION -> "البيان"
    ExportLabel.OPENING -> "افتتاحي"
    ExportLabel.DEBT -> "دين"
    ExportLabel.PAYMENT -> "دفعة"
    ExportLabel.SUPPLIER_DEBT -> "بضاعة بالدين"
    ExportLabel.SUPPLIER_PAYMENT -> "دفع للمورد"
    ExportLabel.TOTAL -> "الإجمالي"
    ExportLabel.SUMMARY -> "الملخص"
    ExportLabel.COLLECTED -> "المحصّل ₪"
    ExportLabel.NET -> "الصافي ₪"
    ExportLabel.TIME -> "الوقت"
    ExportLabel.AMOUNT -> "المبلغ ₪"
    ExportLabel.REGISTERED_BY -> "سجّلها"
    else -> key.name
  }
}
