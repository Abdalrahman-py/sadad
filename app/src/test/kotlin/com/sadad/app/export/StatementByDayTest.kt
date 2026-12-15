package com.sadad.app.export

import com.sadad.app.data.db.Events
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.Direction
import com.sadad.ledger.PaymentMethod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementByDayTest {
  private val zone: ZoneId = ZoneId.of("Asia/Gaza")
  private val oct16 = LocalDate.of(2026, 10, 16)
  private val oct17 = LocalDate.of(2026, 10, 17)
  private val oct18 = LocalDate.of(2026, 10, 18)
  private val oct19 = LocalDate.of(2026, 10, 19)

  private fun local(date: LocalDate, hour: Int, minute: Int = 0): Instant =
      date.atStartOfDay(zone).toInstant().plusSeconds(hour * 3600L + minute * 60L)

  private fun start(date: LocalDate): Instant = date.atStartOfDay(zone).toInstant()

  private fun debt(
      at: Instant,
      contactId: String,
      cents: Long,
      note: String = "بضاعة",
      direction: Direction = Direction.RECEIVABLE,
  ) =
      Commands.debtCreate(
          Events.origin,
          at,
          contactId,
          direction,
          Cents(cents),
          note,
          entityId = UUID.nameUUIDFromBytes("debt-$contactId-$cents".toByteArray()).toString(),
      )

  @Test
  fun movementsAreGroupedByLocalCalendarDayAcrossMidnight() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val laila =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "ليلى",
            entityId = "00000000-0000-4000-8000-000000000002",
        )
    // 23:30 local on the 17th and 00:30 local on the 18th are different days.
    val late = debt(local(oct17, 23, 30), sami.entityId, 1000)
    val early = debt(local(oct18, 0, 30), laila.entityId, 2000)
    // 21:00Z is 00:00 local on the 18th (UTC+3 in October), so it belongs to the 18th.
    val midnight = debt(Instant.parse("2026-10-17T21:00:00Z"), sami.entityId, 3000)

    val days =
        Statement.buildByDay(exportView(sami, laila, late, early, midnight), null, null, null, zone)

    assertEquals(listOf(oct17, oct18), days.map { it.date })
    assertEquals(listOf(late.entityId), days[0].movements.map { it.id })
    assertEquals(listOf(early.entityId, midnight.entityId), days[1].movements.map { it.id })
  }

  @Test
  fun daysWithoutMovementsAreLeftOut() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val first = debt(local(oct17, 9), sami.entityId, 1000)
    val later = debt(local(oct19, 9), sami.entityId, 2000)

    val days =
        Statement.buildByDay(
            exportView(sami, first, later),
            null,
            start(oct17),
            start(oct19).plusSeconds(1),
            zone,
        )

    assertEquals(listOf(oct17, oct19), days.map { it.date })
  }

  @Test
  fun aOneDayExportCarriesOnlyThatDaysMovements() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val before = debt(local(oct16, 23, 59), sami.entityId, 1000)
    val onDay = debt(local(oct17, 12), sami.entityId, 2000)
    val after = debt(local(oct18, 0, 0), sami.entityId, 3000)

    val days =
        Statement.buildByDay(
            exportView(sami, before, onDay, after),
            null,
            start(oct17),
            start(oct18),
            zone,
        )

    assertEquals(listOf(oct17), days.map { it.date })
    assertEquals(listOf(onDay.entityId), days.single().movements.map { it.id })
  }

  @Test
  fun eachDayCarriesItsDebtsCollectedNetAndMovementDetails() {
    val sami =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "سامي",
            entityId = "00000000-0000-4000-8000-000000000001",
        )
    val laila =
        Commands.contactCreate(
            Events.origin,
            start(oct17),
            "ليلى",
            entityId = "00000000-0000-4000-8000-000000000002",
        )
    val samiDebt = debt(local(oct17, 9, 15), sami.entityId, 10000, "خبز")
    val lailaDebt = debt(local(oct17, 10, 0), laila.entityId, 4000, "حليب")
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
    val nextDay = debt(local(oct18, 8), sami.entityId, 5000)

    val days =
        Statement.buildByDay(
            exportView(sami, laila, samiDebt, lailaDebt, samiPayment, nextDay),
            null,
            null,
            null,
            zone,
        )

    val first = days[0]
    assertEquals(oct17, first.date)
    assertEquals(
        listOf(samiDebt.entityId, lailaDebt.entityId, samiPayment.entityId),
        first.movements.map { it.id },
    )
    assertEquals(Cents(14000), first.totalDebt)
    assertEquals(Cents(3000), first.totalPaid)
    assertEquals(Cents(11000), first.net)
    val paymentRow = first.movements.single { it.kind == MovementKind.PAYMENT }
    assertEquals("ليلى", first.movements[1].contactName)
    assertEquals("سامي", paymentRow.contactName)
    assertEquals(Cents(3000), paymentRow.payment)
    assertEquals(Cents.ZERO, paymentRow.debt)
    assertEquals("نقدًا", paymentRow.note)
    assertEquals(local(oct17, 11, 30), paymentRow.date)
    assertEquals("أحمد", paymentRow.createdBy)

    val second = days[1]
    assertEquals(oct18, second.date)
    assertEquals(Cents(5000), second.totalDebt)
    assertEquals(Cents.ZERO, second.totalPaid)
    assertEquals(Cents(5000), second.net)
  }

  @Test
  fun aSingleDayBoundsHelperRecognisesOneLocalDay() {
    assertTrue(Statement.isSingleDay(start(oct17), start(oct18), zone))
    assertFalse(Statement.isSingleDay(start(oct17), start(oct19), zone))
    assertFalse(Statement.isSingleDay(null, start(oct18), zone))
    assertFalse(Statement.isSingleDay(start(oct17), null, zone))
    assertFalse(Statement.isSingleDay(start(oct17).plusSeconds(60), start(oct18), zone))
  }
}
