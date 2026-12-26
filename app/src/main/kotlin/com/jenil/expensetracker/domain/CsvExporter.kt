package com.jenil.expensetracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure Kotlin CSV exporter (RFC 4180) for any inclusive local date range.
 * Formats money using exact integer paise (no floating-point `Double`).
 */
object CsvExporter {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun export(
        transactions: Iterable<ExpenseTransaction>,
        allCategoriesIncludingDeleted: List<Category>,
        startDate: LocalDate,
        endDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val range = MoneyRules.customRange(startDate, endDate, zone)
        val categoryNames = allCategoriesIncludingDeleted.associate { it.id to it.name }
        val filtered = MoneyRules.filterByRange(transactions, range)
            .sortedBy { it.dateTimeMillis }

        val sb = StringBuilder()
        sb.append("Date,Time,Type,Amount (INR),Account,To Account,Category,Note,Location\r\n")
        for (entry in filtered) {
            val dt = Instant.ofEpochMilli(entry.dateTimeMillis).atZone(zone)
            val dateStr = dt.toLocalDate().format(dateFmt)
            val timeStr = dt.toLocalTime().format(timeFmt)
            val typeStr = when (entry.type) {
                TransactionType.DEBIT -> "Spend"
                TransactionType.CREDIT -> "Money In"
                TransactionType.TRANSFER -> "Transfer"
                TransactionType.OPENING -> "Opening"
            }
            val amountStr = formatDecimalPaise(entry.amountPaise)
            val accountStr = if (entry.account == AccountType.UPI) "UPI" else "Cash"
            val toAccountStr = when (entry.toAccount) {
                AccountType.UPI -> "UPI"
                AccountType.CASH -> "Cash"
                null -> ""
            }
            val categoryStr = entry.categoryId?.let { categoryNames[it] } ?: ""
            val noteStr = entry.note.orEmpty()
            val locationStr = entry.locationName.orEmpty()

            sb.append(escapeCsv(dateStr)).append(',')
            sb.append(escapeCsv(timeStr)).append(',')
            sb.append(escapeCsv(typeStr)).append(',')
            sb.append(escapeCsv(amountStr)).append(',')
            sb.append(escapeCsv(accountStr)).append(',')
            sb.append(escapeCsv(toAccountStr)).append(',')
            sb.append(escapeCsv(sanitizeSpreadsheetFormula(categoryStr))).append(',')
            sb.append(escapeCsv(sanitizeSpreadsheetFormula(noteStr))).append(',')
            sb.append(escapeCsv(sanitizeSpreadsheetFormula(locationStr))).append("\r\n")
        }
        return sb.toString()
    }

    private fun formatDecimalPaise(paise: Long): String {
        val negative = paise < 0L
        val abs = kotlin.math.abs(paise)
        val rupees = abs / 100L
        val rem = (abs % 100L).toString().padStart(2, '0')
        return if (negative) "-$rupees.$rem" else "$rupees.$rem"
    }

    private fun sanitizeSpreadsheetFormula(value: String): String {
        if (value.isEmpty()) return value
        return when (value[0]) {
            '=', '+', '-', '@', '\t', '\r' -> "'$value"
            else -> value
        }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
