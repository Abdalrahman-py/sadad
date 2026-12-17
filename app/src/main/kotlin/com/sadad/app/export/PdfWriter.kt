package com.sadad.app.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.sadad.ledger.Cents
import java.io.OutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class PdfWriter(private val labels: ExportLabels) {
  private val geometry = PdfLayout()
  private val ink = Color.rgb(20, 51, 42)
  private val green = Color.rgb(6, 75, 66)
  private val border = Color.rgb(199, 221, 211)

  fun write(
      statements: List<ContactStatement>,
      store: String,
      owner: String,
      period: String,
      out: OutputStream,
  ) {
    require(statements.isNotEmpty()) { "No contacts to export" }
    val document = PdfDocument()
    try {
      var pageNumber = 0
      for (statement in statements) {
        val rows = renderRows(statement, geometry.columns)
        val pages = geometry.paginate(listOf(rows.map { it.height }))
        for (page in pages) {
          val current = startPage(document, ++pageNumber)
          try {
            val canvas = current.canvas
            header(canvas, statement, store, owner, period, pageNumber)
            drawTable(
                canvas = canvas,
                headers = labels.columns,
                rows = rows,
                page = page.rows,
                top = geometry.tableTop,
                headerHeight = geometry.tableHeaderHeight,
                columns = geometry.columns,
            )
          } finally {
            document.finishPage(current)
          }
        }
      }
      document.writeTo(out)
    } finally {
      document.close()
    }
  }

  /**
   * The store's by-day PDF: a summary page (one row per Day, plus a total) then one section per Day
   * with its Movements. [singleDay] writes only the Day's section, with no summary.
   */
  fun writeDays(
      days: List<DayStatement>,
      store: String,
      owner: String,
      period: String,
      singleDay: Boolean,
      out: OutputStream,
      zone: ZoneId = ZoneId.systemDefault(),
  ) {
    val document = PdfDocument()
    try {
      var pageNumber = 0
      if (!singleDay || days.isEmpty()) {
        val columns = geometry.summaryColumns
        val rows =
            summaryRows(days).flatMap { row ->
              splitRow(
                      row.cells,
                      row.total,
                      columns,
                      setOf(1, 2, 3),
                      geometry.summaryCapacity,
                      0,
                  )
                  .asSequence()
            }
        val pages = geometry.paginateSummary(rows.map { it.height })
        for (page in pages) {
          val current = startPage(document, ++pageNumber)
          try {
            val canvas = current.canvas
            summaryHeader(canvas, store, owner, period, pageNumber)
            val headers =
                listOf(
                    labels[ExportLabel.DATE],
                    labels[ExportLabel.DEBT_COLUMN],
                    labels[ExportLabel.COLLECTED],
                    labels[ExportLabel.NET],
                )
            drawTable(
                canvas = canvas,
                headers = headers,
                rows = rows,
                page = page,
                top = geometry.summaryTop,
                headerHeight = geometry.summaryHeaderHeight,
                columns = columns,
            )
          } finally {
            document.finishPage(current)
          }
        }
      }
      val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withZone(zone)
      for (day in days) {
        val columns = geometry.dayColumns
        val rows =
            day.movements.flatMap { movement ->
              val isDebt = movement.kind == MovementKind.DEBT
              val cells =
                  listOf(
                      time.format(movement.date),
                      movement.contactName,
                      labels[if (isDebt) ExportLabel.DEBT else ExportLabel.PAYMENT],
                      (if (isDebt) movement.debt else movement.payment).decimal(),
                      movement.note,
                      movement.createdBy,
                  )
              splitRow(cells, false, columns, setOf(3), geometry.dayCapacity, 4).asSequence()
            }
        val pages = geometry.paginateDays(listOf(rows.map { it.height }))
        for (page in pages) {
          val current = startPage(document, ++pageNumber)
          try {
            val canvas = current.canvas
            dayHeader(canvas, day.date, store, owner, period, pageNumber)
            val headers =
                listOf(
                    labels[ExportLabel.TIME],
                    labels[ExportLabel.CONTACT],
                    labels[ExportLabel.MOVEMENT],
                    labels[ExportLabel.AMOUNT],
                    labels[ExportLabel.DESCRIPTION],
                    labels[ExportLabel.REGISTERED_BY],
                )
            drawTable(
                canvas = canvas,
                headers = headers,
                rows = rows,
                page = page.rows,
                top = geometry.dayTop,
                headerHeight = geometry.dayHeaderHeight,
                columns = columns,
            )
          } finally {
            document.finishPage(current)
          }
        }
      }
      document.writeTo(out)
    } finally {
      document.close()
    }
  }

  private fun renderRows(statement: ContactStatement, columns: List<Int>): List<RenderRow> =
      statement
          .tableRows(labels)
          .flatMap { row ->
            splitRow(row.cells, row.total, columns, setOf(2, 3, 4, 5), geometry.capacity, 1)
                .asSequence()
          }
          .toList()

  private fun summaryRows(days: List<DayStatement>): List<TableRow> {
    val rows = mutableListOf<TableRow>()
    var totalDebt = Cents.ZERO
    var totalPaid = Cents.ZERO
    for (day in days) {
      totalDebt += day.totalDebt
      totalPaid += day.totalPaid
      rows +=
          TableRow(
              listOf(
                  day.date.toString(),
                  day.totalDebt.decimal(),
                  day.totalPaid.decimal(),
                  day.net.decimal(),
              )
          )
    }
    rows +=
        TableRow(
            listOf(
                labels[ExportLabel.TOTAL],
                totalDebt.decimal(),
                totalPaid.decimal(),
                (totalDebt - totalPaid).decimal(),
            ),
            total = true,
        )
    return rows
  }

  private fun startPage(document: PdfDocument, number: Int): PdfDocument.Page =
      document.startPage(
          PdfDocument.PageInfo.Builder(geometry.width, geometry.height, number).create()
      )

  private fun drawTable(
      canvas: Canvas,
      headers: List<String>,
      rows: List<RenderRow>,
      page: IntRange,
      top: Int,
      headerHeight: Int,
      columns: List<Int>,
  ) {
    val heads = headers.mapIndexed { column, value ->
      cell(value, columns[column], bold = true, header = true)
    }
    drawRow(canvas, heads, top, headerHeight, green, columns)
    var y = top + headerHeight
    for (index in page) {
      val row = rows[index]
      val fill =
          if (row.total) Color.rgb(213, 239, 228)
          else if (index % 2 == 1) Color.rgb(243, 250, 247) else Color.WHITE
      drawRow(canvas, row.cells, y, row.height, fill, columns)
      y += row.height
    }
  }

  private data class RenderRow(val cells: List<StaticLayout>, val height: Int, val total: Boolean)

  /** Split on actual laid-out line boundaries, including unbroken text and surrogate pairs. */
  private fun splitRow(
      cells: List<String>,
      total: Boolean,
      columns: List<Int>,
      shrink: Set<Int>,
      capacity: Int,
      continuedColumn: Int,
  ): List<RenderRow> {
    val result = mutableListOf<RenderRow>()
    var remaining = cells
    do {
      val parts = mutableListOf<String>()
      val rest = mutableListOf<String>()
      remaining.forEachIndexed { column, value ->
        val full = cell(value, columns[column], bold = total, shrink = column in shrink)
        var lines = 0
        // A split after a newline creates a trailing empty line in the fragment's layout.
        val spareLine = full.paint.fontMetricsInt.let { it.descent - it.ascent }
        while (
            lines < full.lineCount && full.getLineBottom(lines) <= capacity - 16 - spareLine
        ) lines++
        check(lines > 0) { "A PDF line must fit within the page body" }
        var end = full.getLineEnd(lines - 1)
        if (end < value.length && end > 0 && Character.isHighSurrogate(value[end - 1])) end--
        parts += value.substring(0, end)
        rest += value.substring(end)
      }
      val layouts = parts.mapIndexed { column, value ->
        cell(value, columns[column], bold = total, shrink = column in shrink)
      }
      val height = maxOf(28, layouts.maxOf { it.height } + 16)
      result += RenderRow(layouts, height, total)
      remaining =
          if (rest.any { it.isNotEmpty() })
              rest.toMutableList().apply {
                if (this[continuedColumn].isEmpty())
                    this[continuedColumn] = labels[ExportLabel.CONTINUED]
              }
          else emptyList()
    } while (remaining.isNotEmpty())
    return result
  }

  private fun cell(
      value: String,
      width: Int,
      bold: Boolean = false,
      header: Boolean = false,
      shrink: Boolean = false,
  ): StaticLayout {
    val paint = textPaint(if (header) 10f else 11f, if (header) Color.WHITE else ink, bold)
    if (!header && shrink) {
      while (paint.textSize > 7f && paint.measureText(value) > width - 10) paint.textSize -= 1f
    }
    return layout(value, width - 10, paint)
  }

  private fun drawRow(
      canvas: Canvas,
      cells: List<StaticLayout>,
      top: Int,
      height: Int,
      fill: Int,
      columns: List<Int>,
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var right = (geometry.width - geometry.margin).toFloat()
    cells.forEachIndexed { column, text ->
      val left = right - columns[column]
      paint.style = Paint.Style.FILL
      paint.color = fill
      canvas.drawRect(left, top.toFloat(), right, (top + height).toFloat(), paint)
      paint.style = Paint.Style.STROKE
      paint.color = border
      paint.strokeWidth = 0.7f
      canvas.drawRect(left, top.toFloat(), right, (top + height).toFloat(), paint)
      canvas.save()
      canvas.translate(left + 5f, top + (height - text.height) / 2f)
      text.draw(canvas)
      canvas.restore()
      right = left
    }
  }

  private fun header(
      canvas: Canvas,
      statement: ContactStatement,
      store: String,
      owner: String,
      period: String,
      number: Int,
  ) {
    brandHeader(canvas, store, owner)
    block(
        canvas,
        "${labels[ExportLabel.CONTACT]}: ${statement.contact.name}",
        132,
        32,
        14f,
        bold = true,
    )
    block(canvas, "${labels[ExportLabel.PHONE]}: ${statement.contact.phone}", 164, 22, 11f)
    block(canvas, "${labels[ExportLabel.PERIOD]}: $period", 186, 26, 11f)
    block(
        canvas,
        "${labels[ExportLabel.OPENING]}: ${statement.opening.decimal()} ₪   |   ${labels[ExportLabel.CLOSING_DESCRIPTION]}: ${statement.closing.decimal()} ₪",
        212,
        26,
        11f,
        bold = true,
    )
    footer(canvas, "${statement.contact.name} | ${labels[ExportLabel.PAGE]} $number")
  }

  private fun summaryHeader(
      canvas: Canvas,
      store: String,
      owner: String,
      period: String,
      number: Int,
  ) {
    brandHeader(canvas, store, owner)
    block(canvas, "${labels[ExportLabel.PERIOD]}: $period", 132, 26, 11f)
    footer(canvas, "${labels[ExportLabel.SUMMARY]} | ${labels[ExportLabel.PAGE]} $number")
  }

  private fun dayHeader(
      canvas: Canvas,
      date: LocalDate,
      store: String,
      owner: String,
      period: String,
      number: Int,
  ) {
    brandHeader(canvas, store, owner)
    block(canvas, "${labels[ExportLabel.DATE]}: $date", 132, 30, 14f, bold = true)
    block(canvas, "${labels[ExportLabel.PERIOD]}: $period", 160, 26, 11f)
    footer(canvas, "$date | ${labels[ExportLabel.PAGE]} $number")
  }

  private fun brandHeader(canvas: Canvas, store: String, owner: String) {
    canvas.drawColor(Color.WHITE)
    canvas.drawRect(0f, 0f, geometry.width.toFloat(), 70f, Paint().apply { color = green })
    block(canvas, labels[ExportLabel.TITLE], 18, 38, 22f, bold = true, color = Color.WHITE)
    block(canvas, "${labels[ExportLabel.STORE]}: $store", 80, 28, 12f)
    block(canvas, "${labels[ExportLabel.OWNER]}: $owner", 108, 24, 11f)
  }

  private fun footer(canvas: Canvas, value: String) {
    canvas.drawLine(
        geometry.margin.toFloat(),
        802f,
        (geometry.width - geometry.margin).toFloat(),
        802f,
        Paint().apply { color = border },
    )
    block(canvas, value, 810, 24, 10f)
  }

  private fun block(
      canvas: Canvas,
      value: String,
      top: Int,
      height: Int,
      size: Float,
      bold: Boolean = false,
      color: Int = ink,
  ) {
    val paint = textPaint(size, color, bold)
    val width = geometry.width - 2 * geometry.margin
    val text =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setMaxLines(maxOf(1, height / paint.fontMetricsInt.let { it.descent - it.ascent }))
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    canvas.save()
    canvas.translate(geometry.margin.toFloat(), top.toFloat())
    text.draw(canvas)
    canvas.restore()
  }

  private fun textPaint(size: Float, color: Int, bold: Boolean) =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
      }

  private fun layout(value: String, width: Int, paint: TextPaint): StaticLayout =
      StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setTextDirection(TextDirectionHeuristics.RTL)
          .setIncludePad(false)
          .build()
}
