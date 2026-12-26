package com.sadad.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** A segmented group rounds its outside 28dp and the joins between rows 8dp. */
class SegmentedListTest {
  private val single = RoundedCornerShape(28.dp)
  private val first = RoundedCornerShape(28.dp, 28.dp, 8.dp, 8.dp)
  private val middle = RoundedCornerShape(8.dp)
  private val last = RoundedCornerShape(8.dp, 8.dp, 28.dp, 28.dp)

  @Test
  fun aLoneRowIsRoundOnEverySide() {
    assertEquals(single, segmentShape(0, 1))
  }

  @Test
  fun twoRowsMeetWithSmallCorners() {
    assertEquals(listOf(first, last), List(2) { segmentShape(it, 2) })
  }

  @Test
  fun aMiddleRowHasSmallCornersAllRound() {
    assertEquals(listOf(first, middle, last), List(3) { segmentShape(it, 3) })
  }

  @Test
  fun rowsSitThreeDpApart() {
    assertEquals(3.dp, SegmentedGap)
  }
}
