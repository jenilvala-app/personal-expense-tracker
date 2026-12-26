package com.jenil.expensetracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Structured statement data prepared for PDF export (pure Kotlin, JVM-testable). */
data class PdfStatementRow(
    val dateText: String,
    val title: String,
    val accountText: String,
    val detailText: String,
    val amountText: String,
)

data class PdfStatementDocumentData(
    val periodTitle: String,
    val generatedText: String,
    val entryCount: Int,
    val totalSpentText: String,
    val totalIncomeText: String,
    val spentUpiText: String,
    val spentCashText: String,
    val rows: List<PdfStatementRow>,
)

object StatementFormatter {
    private val dateRangeFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val rowDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun buildStatement(
        transactions: Iterable<ExpenseTransaction>,
        categories: List<Category>,
        startDate: LocalDate,
        endDate: LocalDate,
        generatedAtMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): PdfStatementDocumentData {
        val bounds = MoneyRules.customRange(startDate, endDate, zone)
        val filtered = MoneyRules.filterByRange(transactions, bounds)
            .sortedWith(
                compareByDescending<ExpenseTransaction> { it.dateTimeMillis }
                    .thenByDescending { it.createdAtMillis }
                    .thenBy { it.id },
            )
        val categoryNames = categories.associate { it.id to it.name }

        var totalSpent = 0L
        var totalIncome = 0L
        var upiSpent = 0L
        var cashSpent = 0L

        val rows = filtered.map { entry ->
            when (entry.type) {
                TransactionType.DEBIT -> {
                    val share = entry.personalSharePaise()
                    totalSpent += share
                    if (entry.account == AccountType.UPI) upiSpent += share else cashSpent += share
                }
                TransactionType.CREDIT -> totalIncome += entry.amountPaise
                TransactionType.TRANSFER, TransactionType.OPENING -> Unit
            }
            val title = when (entry.type) {
                TransactionType.CREDIT -> entry.note ?: "Money in"
                TransactionType.DEBIT -> entry.note ?: categoryNames[entry.categoryId] ?: "Spend"
                TransactionType.TRANSFER -> {
                    val from = if (entry.account == AccountType.UPI) "UPI" else "Cash"
                    val to = if (entry.toAccount == AccountType.UPI) "UPI" else "Cash"
                    entry.note ?: "$from → $to"
                }
                TransactionType.OPENING -> "Opening balance"
            }
            val accLabel = when (entry.type) {
                TransactionType.TRANSFER -> {
                    val from = if (entry.account == AccountType.UPI) "UPI" else "Cash"
                    val to = if (entry.toAccount == AccountType.UPI) "UPI" else "Cash"
                    "$from → $to"
                }
                else -> if (entry.account == AccountType.UPI) "UPI" else "Cash"
            }
            val details = buildList {
                if (entry.type == TransactionType.DEBIT) {
                    categoryNames[entry.categoryId]?.let { add(it) }
                }
                entry.locationName?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (entry.splitOwedPaise > 0L) {
                    val status = if (entry.splitSettled) "Settled" else "${MoneyRules.formatInr(entry.splitOwedPaise)} owed"
                    add("Split: $status")
                }
            }.joinToString(" · ").ifEmpty { "—" }

            val amountText = when (entry.type) {
                TransactionType.CREDIT -> "+${MoneyRules.formatInr(entry.amountPaise)}"
                TransactionType.DEBIT -> "-${MoneyRules.formatInr(entry.amountPaise)}"
                TransactionType.TRANSFER, TransactionType.OPENING -> MoneyRules.formatInr(entry.amountPaise)
            }
            val dateText = Instant.ofEpochMilli(entry.dateTimeMillis).atZone(zone).toLocalDate().format(rowDateFmt)
            PdfStatementRow(
                dateText = dateText,
                title = title,
                accountText = accLabel,
                detailText = details,
                amountText = amountText,
            )
        }

        val generatedDate = Instant.ofEpochMilli(generatedAtMillis).atZone(zone).toLocalDate().format(dateRangeFmt)
        return PdfStatementDocumentData(
            periodTitle = "${startDate.format(dateRangeFmt)} – ${endDate.format(dateRangeFmt)}",
            generatedText = "Generated on $generatedDate",
            entryCount = rows.size,
            totalSpentText = MoneyRules.formatInr(totalSpent),
            totalIncomeText = MoneyRules.formatInr(totalIncome),
            spentUpiText = MoneyRules.formatInr(upiSpent),
            spentCashText = MoneyRules.formatInr(cashSpent),
            rows = rows,
        )
    }
}
