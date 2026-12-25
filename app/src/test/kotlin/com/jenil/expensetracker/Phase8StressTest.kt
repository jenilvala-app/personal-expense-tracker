package com.jenil.expensetracker

import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.PeriodWindow
import com.jenil.expensetracker.domain.ReportPeriodType
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class Phase8StressTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val categories = DefaultCategories.seed(1L)

    @Test
    fun handles5000EntriesAccuratelyAcrossBalancesHistoryReportsAndBackupCodec() {
        val baseDate = LocalDate.of(2026, 1, 1)
        val entries = ArrayList<ExpenseTransaction>(5_000)
        var expectedSpentPaise = 0L
        var expectedUpiSpentPaise = 0L
        var expectedCashSpentPaise = 0L

        for (i in 0 until 5_000) {
            val dayOffset = (i % 365).toLong()
            val dt = baseDate.plusDays(dayOffset).atTime(i % 24, i % 60).atZone(ist).toInstant().toEpochMilli()
            val account = if (i % 2 == 0) AccountType.UPI else AccountType.CASH
            val amountPaise = (i % 250 + 1) * 100L // ₹1.00 .. ₹250.00
            val catId = categories[i % categories.size].id
            entries += ExpenseTransaction(
                id = "tx-$i",
                type = TransactionType.DEBIT,
                amountPaise = amountPaise,
                account = account,
                categoryId = catId,
                note = if (i % 10 == 0) "tea $i" else "item $i",
                dateTimeMillis = dt,
                createdAtMillis = dt,
                updatedAtMillis = dt,
            )
            expectedSpentPaise += amountPaise
            if (account == AccountType.UPI) expectedUpiSpentPaise += amountPaise else expectedCashSpentPaise += amountPaise
        }

        val summary = MoneyRules.calculateBalanceSummary(entries)
        assertEquals(expectedSpentPaise, summary.totalSpentPaise)
        assertEquals(-expectedUpiSpentPaise, summary.upiBalancePaise)
        assertEquals(-expectedCashSpentPaise, summary.cashBalancePaise)

        val yearReport = ReportsLogic.buildReport(
            entries,
            categories,
            PeriodWindow.forDate(ReportPeriodType.YEAR, baseDate),
            ist,
        )
        assertEquals(expectedSpentPaise, yearReport.totalSpentPaise)
        assertEquals(expectedUpiSpentPaise, yearReport.spentByUpiPaise)
        assertEquals(expectedCashSpentPaise, yearReport.spentByCashPaise)

        val teaGroups = ReportsLogic.filterAndGroupTransactions(entries, HistoryFilter(query = "tea"), ist)
        assertEquals(500, teaGroups.sumOf { it.entries.size })

        val payload = BackupPayload(updatedAtMillis = 999L, categories = categories, transactions = entries)
        val decoded = BackupCodec.decode(BackupCodec.encode(payload))
        assertTrue(decoded is BackupParseResult.Ok)
        assertEquals(5_000, (decoded as BackupParseResult.Ok).payload.transactions.size)
    }

    @Test
    fun handlesBigAmountsAndLeapYearOrNewYearBoundaries() {
        val big1 = 99_999_999_999L // ₹99,99,99,999.99
        val big2 = 100_000_000_000L // ₹1,00,00,00,000.00
        assertEquals("₹99,99,99,999.99", MoneyRules.formatInr(big1))
        assertEquals(big1, MoneyRules.parseRupeesToPaise("99,99,99,999.99"))

        val dec31 = LocalDateTime.of(2026, 12, 31, 23, 59, 59, 999_000_000).atZone(ist).toInstant().toEpochMilli()
        val jan1 = LocalDateTime.of(2027, 1, 1, 0, 0, 0, 0).atZone(ist).toInstant().toEpochMilli()
        val leapDay = LocalDateTime.of(2028, 2, 29, 12, 0).atZone(ist).toInstant().toEpochMilli()

        val entries = listOf(
            ExpenseTransaction("big1", TransactionType.CREDIT, big1, AccountType.UPI, dateTimeMillis = dec31, createdAtMillis = dec31, updatedAtMillis = dec31),
            ExpenseTransaction("big2", TransactionType.CREDIT, big2, AccountType.CASH, dateTimeMillis = jan1, createdAtMillis = jan1, updatedAtMillis = jan1),
            ExpenseTransaction("leap", TransactionType.DEBIT, 5_000L, AccountType.CASH, categoryId = "cat_food", dateTimeMillis = leapDay, createdAtMillis = leapDay, updatedAtMillis = leapDay),
        )
        assertEquals(big1 + big2 - 5_000L, MoneyRules.calculateBalanceSummary(entries).totalBalancePaise)

        val year2026 = ReportsLogic.buildReport(entries, categories, PeriodWindow.forDate(ReportPeriodType.YEAR, LocalDate.of(2026, 5, 1)), ist)
        assertEquals(big1, year2026.totalIncomePaise)
        val feb2028 = ReportsLogic.buildReport(entries, categories, PeriodWindow.forDate(ReportPeriodType.MONTH, LocalDate.of(2028, 2, 1)), ist)
        assertEquals(29L, feb2028.window.dayCount)
        assertEquals(5_000L, feb2028.totalSpentPaise)
    }
}
