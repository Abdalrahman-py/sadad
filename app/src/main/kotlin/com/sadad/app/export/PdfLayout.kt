package com.sadad.app.export

data class StatementPage(
    val contactIndex: Int,
    val rows: IntRange,
    val repeatHeader: Boolean = true,
)

/** One page of a Day's section in a by-day PDF export. */
data class DayPage(
    val dayIndex: Int,
    val rows: IntRange,
    val repeatHeader: Boolean = true,
)

/** Geometry in A4 points shared by the renderer and JVM pagination tests. */
class PdfLayout {
  val width = 595
  val height = 842
  val margin = 36
  val tableTop = 240
  val tableHeaderHeight = 30
  val bottom = height - 52
  val capacity = bottom - tableTop - tableHeaderHeight
  val columns = listOf(74, 45, 58, 58, 66, 74, 148)

  val summaryTop = 170
  val summaryHeaderHeight = 30
  val summaryCapacity = bottom - summaryTop - summaryHeaderHeight
  val summaryColumns = listOf(148, 125, 125, 125)

  val dayTop = 200
  val dayHeaderHeight = 30
  val dayCapacity = bottom - dayTop - dayHeaderHeight
  val dayColumns = listOf(48, 94, 48, 62, 150, 121)

  fun paginate(contactRows: List<List<Int>>): List<StatementPage> = buildList {
    contactRows.forEachIndexed { contactIndex, heights ->
      paginateRows(heights, capacity).forEach { rows ->
        add(StatementPage(contactIndex, rows))
      }
    }
  }

  fun paginateSummary(heights: List<Int>): List<IntRange> = paginateRows(heights, summaryCapacity)

  fun paginateDays(days: List<List<Int>>): List<DayPage> = buildList {
    days.forEachIndexed { dayIndex, heights ->
      paginateRows(heights, dayCapacity).forEach { rows -> add(DayPage(dayIndex, rows)) }
    }
  }

  private fun paginateRows(heights: List<Int>, limit: Int): List<IntRange> = buildList {
    var start = 0
    var used = 0
    heights.forEachIndexed { index, rowHeight ->
      require(rowHeight in 1..limit) { "Split oversized rows before pagination" }
      if (used + rowHeight > limit) {
        add(start until index)
        start = index
        used = 0
      }
      used += rowHeight
    }
    add(start until heights.size)
  }
}
