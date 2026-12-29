package com.sadad.app.ui.components

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesTest {
  @Test
  fun timeIs12HourWithArabicMarker() {
    val at = Instant.parse("2026-11-11T17:42:00Z")
    assertEquals("5:42 م", formatTime(at, ZoneOffset.UTC))
  }
}
