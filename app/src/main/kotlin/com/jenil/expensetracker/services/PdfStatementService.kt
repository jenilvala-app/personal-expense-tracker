package com.jenil.expensetracker.services

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.StatementFormatter
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/** Renders a clean paginated A4 PDF statement using native [PdfDocument] and shares it via [FileProvider]. */
object PdfStatementService {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val FOOTER_Y = 810f

    fun exportAndSharePdf(
        context: Context,
        transactions: Iterable<ExpenseTransaction>,
        categories: List<Category>,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Boolean = runCatching {
        val statement = StatementFormatter.buildStatement(
            transactions = transactions,
            categories = categories,
            startDate = startDate,
            endDate = endDate,
            generatedAtMillis = System.currentTimeMillis(),
        )
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "statement_${startDate}_to_${endDate}.pdf")

        val doc = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111317")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#5A6270")
                textSize = 10f
            }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F4F5F7")
                style = Paint.Style.FILL
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#3B4250")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rowTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#14171D")
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rowSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#5C6472")
                textSize = 8.8f
            }
            val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#14171D")
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#E3E6EC")
                strokeWidth = 0.8f
            }

            val rowsPerPage = 16
            val rowHeight = 36f
            val totalPages = if (statement.rows.isEmpty()) 1 else ((statement.rows.size - 1) / rowsPerPage) + 1

            for (pageIndex in 0 until totalPages) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create())
                val canvas = page.canvas
                var y = 48f

                if (pageIndex == 0) {
                    canvas.drawText("Personal Expense Tracker", MARGIN_X, y, titlePaint)
                    y += 16f
                    canvas.drawText("Statement · ${statement.periodTitle}  ·  ${statement.generatedText}", MARGIN_X, y, subPaint)
                    y += 18f

                    // Summary box
                    canvas.drawRoundRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 66f, 10f, 10f, cardBgPaint)
                    val colW = (PAGE_WIDTH - MARGIN_X * 2f) / 4f
                    val summaryItems = listOf(
                        "Net spent" to statement.totalSpentText,
                        "Money in" to statement.totalIncomeText,
                        "UPI spent" to statement.spentUpiText,
                        "Cash spent" to statement.spentCashText,
                    )
                    summaryItems.forEachIndexed { idx, (k, v) ->
                        val cx = MARGIN_X + 14f + idx * colW
                        canvas.drawText(k, cx, y + 23f, subPaint)
                        canvas.drawText(v, cx, y + 44f, rowTitlePaint)
                    }
                    y += 88f
                } else {
                    canvas.drawText("Personal Expense Tracker · ${statement.periodTitle}", MARGIN_X, y, rowTitlePaint)
                    y += 22f
                }

                // Table header
                canvas.drawText("DATE", MARGIN_X, y, headerPaint)
                canvas.drawText("ENTRY & DETAILS", MARGIN_X + 64f, y, headerPaint)
                canvas.drawText("ACCOUNT", MARGIN_X + 356f, y, headerPaint)
                val rightHeader = Paint(headerPaint).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("AMOUNT", PAGE_WIDTH - MARGIN_X, y, rightHeader)
                y += 8f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
                y += 16f

                val startIdx = pageIndex * rowsPerPage
                val endIdx = minOf(startIdx + rowsPerPage, statement.rows.size)
                if (statement.rows.isEmpty()) {
                    canvas.drawText("No entries recorded in this date range.", MARGIN_X, y + 12f, subPaint)
                } else {
                    for (i in startIdx until endIdx) {
                        val row = statement.rows[i]
                        canvas.drawText(row.dateText, MARGIN_X, y, rowSubPaint)
                        canvas.drawText(ellipsize(row.title, 36), MARGIN_X + 64f, y, rowTitlePaint)
                        canvas.drawText(ellipsize(row.detailText, 44), MARGIN_X + 64f, y + 12f, rowSubPaint)
                        canvas.drawText(row.accountText, MARGIN_X + 356f, y, rowSubPaint)
                        canvas.drawText(row.amountText, PAGE_WIDTH - MARGIN_X, y, amountPaint)
                        y += rowHeight - 8f
                        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
                        y += 10f
                    }
                }

                canvas.drawText(
                    "Entries: ${statement.entryCount}   ·   Page ${pageIndex + 1} of $totalPages",
                    MARGIN_X,
                    FOOTER_Y,
                    subPaint,
                )
                doc.finishPage(page)
            }

            FileOutputStream(file).use { out -> doc.writeTo(out) }
        } finally {
            doc.close()
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Expense Statement (${statement.periodTitle})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Export PDF statement")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    private fun ellipsize(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"
}
