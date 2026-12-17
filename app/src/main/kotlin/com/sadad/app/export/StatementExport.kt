package com.sadad.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.sadad.app.feature.lock.AppLock
import com.sadad.ledger.LedgerView
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StatementHeader(val store: String, val owner: String, val periodLabel: String)

enum class StatementFormat(val mimeType: String) {
  PDF("application/pdf"),
  XLSX(XlsxWriter.MIME),
}

/** Writes a statement for a half-open period: `from` inclusive, `to` exclusive. */
object StatementExport {
  suspend fun save(
      context: Context,
      uri: Uri,
      format: StatementFormat,
      header: StatementHeader,
      view: LedgerView,
      contactId: String?,
      from: Instant?,
      to: Instant?,
  ) =
      withContext(Dispatchers.IO) {
        val labels = ExportLabels.from(context)
        val zone = ZoneId.systemDefault()
        when {
          format == StatementFormat.XLSX -> {
            val days = days(view, contactId, from, to, zone)
            val out =
                context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IOException("Cannot open statement document")
            out.use {
              XlsxWriter(labels)
                  .writeDays(
                      days = days,
                      store = header.store,
                      owner = header.owner,
                      period = header.periodLabel,
                      singleDay = Statement.isSingleDay(from, to, zone),
                      out = it,
                      zone = zone,
                  )
            }
          }
          contactId == null -> {
            val days = days(view, contactId, from, to, zone)
            val out =
                context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IOException("Cannot open statement document")
            out.use {
              PdfWriter(labels)
                  .writeDays(
                      days = days,
                      store = header.store,
                      owner = header.owner,
                      period = header.periodLabel,
                      singleDay = Statement.isSingleDay(from, to, zone),
                      out = it,
                      zone = zone,
                  )
            }
          }
          else -> {
            val statements = statements(view, contactId, from, to)
            val out =
                context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IOException("Cannot open statement document")
            out.use { write(format, labels, header, statements, it) }
          }
        }
      }

  /** Deletes the statement PDFs still in the cache; a file that refuses is only logged. */
  suspend fun clearExports(context: Context) =
      withContext(Dispatchers.IO) {
        File(context.cacheDir, "exports").listFiles()?.forEach { file ->
          if (!file.delete()) Log.w("StatementExport", "cannot delete ${file.path}")
        }
      }

  suspend fun writePdf(
      context: Context,
      header: StatementHeader,
      view: LedgerView,
      contactId: String?,
      from: Instant?,
      to: Instant?,
  ): Uri =
      withContext(Dispatchers.IO) {
        clearExports(context)
        val labels = ExportLabels.from(context)
        val zone = ZoneId.systemDefault()
        val directory = File(context.cacheDir, "exports")
        if (!directory.isDirectory && !directory.mkdirs())
            throw IOException("Cannot create exports directory")
        val file = File.createTempFile("statement-", ".pdf", directory)
        try {
          file.outputStream().use { out ->
            if (contactId == null) {
              val days = days(view, contactId, from, to, zone)
              PdfWriter(labels)
                  .writeDays(
                      days = days,
                      store = header.store,
                      owner = header.owner,
                      period = header.periodLabel,
                      singleDay = Statement.isSingleDay(from, to, zone),
                      out = out,
                      zone = zone,
                  )
            } else {
              val statements = statements(view, contactId, from, to)
              write(StatementFormat.PDF, labels, header, statements, out)
            }
          }
          FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        } catch (error: Throwable) {
          file.delete()
          throw error
        }
      }

  suspend fun sharePdf(
      context: Context,
      header: StatementHeader,
      view: LedgerView,
      contactId: String?,
      from: Instant?,
      to: Instant?,
  ) {
    val uri = writePdf(context, header, view, contactId, from, to)
    // Document creation is IO work; only launching Android's chooser belongs to the UI thread.
    withContext(Dispatchers.Main) {
      val send =
          Intent(Intent.ACTION_SEND).apply {
            type = StatementFormat.PDF.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("statement", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
      val chooser =
          Intent.createChooser(send, context.getString(ExportLabel.SHARE.resourceId)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = send.clipData
          }
      context.startActivity(chooser)
      // Arm only after a successful launch, before Android delivers the background lifecycle
      // event.
      AppLock.get(context).skipNextLock()
    }
  }

  private fun statements(
      view: LedgerView,
      contactId: String?,
      from: Instant?,
      to: Instant?,
  ): List<ContactStatement> =
      Statement.build(view, contactId, from, to).also {
        require(it.isNotEmpty()) { "No contacts to export" }
      }

  private fun days(
      view: LedgerView,
      contactId: String?,
      from: Instant?,
      to: Instant?,
      zone: ZoneId = ZoneId.systemDefault(),
  ): List<DayStatement> {
    require(view.contacts.any { contactId == null || it.id == contactId }) {
      "No contacts to export"
    }
    return Statement.buildByDay(view, contactId, from, to, zone)
  }

  private fun write(
      format: StatementFormat,
      labels: ExportLabels,
      header: StatementHeader,
      statements: List<ContactStatement>,
      out: OutputStream,
  ) {
    when (format) {
      StatementFormat.PDF ->
          PdfWriter(labels).write(statements, header.store, header.owner, header.periodLabel, out)
      StatementFormat.XLSX ->
          XlsxWriter(labels).write(statements, header.store, header.owner, header.periodLabel, out)
    }
  }
}
