package com.jenil.expensetracker

import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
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

class ReportsLogicTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val categories: List<Category> = DefaultCategories.seed(1L)

    @Test
    fun monthReportMatchesHandCalculationIncludingMidnightAndMonthBoundaries() {
        val entries = listOf(
            // Opening balance (must NOT count as spend or income)
            tx("op1", TransactionType.OPENING, 500_000L, AccountType.UPI, 2026, 3, 1, 0, 0),
            // Last millisecond of previous month (Feb 28, 23:59:59.999) -> previous month ONLY
            tx("prev", TransactionType.DEBIT, 10_000L, AccountType.CASH, 2026, 2, 28, 23, 59, 59, 999, "cat_food", "late feb"),
            // Exact start of March (Mar 1, 00:00:00.000) -> INCLUDED in March
            tx("m1", TransactionType.DEBIT, 5_000L, AccountType.UPI, 2026, 3, 1, 0, 0, 0, 0, "cat_tea_snacks", "midnight tea"),
            // Transfer in March (must NOT count as spend or income)
            tx("tr", TransactionType.TRANSFER, 40_000L, AccountType.UPI, 2026, 3, 10, 12, 0, toAccount = AccountType.CASH),
            // Money in March
            tx("in1", TransactionType.CREDIT, 150_000L, AccountType.UPI, 2026, 3, 15, 9, 0),
            // Last millisecond of March (Mar 31, 23:59:59.999) -> INCLUDED in March
            tx("m2", TransactionType.DEBIT, 26_000L, AccountType.CASH, 2026, 3, 31, 23, 59, 59, 999, "cat_grocery", "late march"),
            // Exact start of April (Apr 1, 00:00:00.000) -> EXCLUDED from March
            tx("next", TransactionType.DEBIT, 99_000L, AccountType.UPI, 2026, 4, 1, 0, 0, 0, 0, "cat_shopping"),
        )

        val march = PeriodWindow.forDate(ReportPeriodType.MONTH, LocalDate.of(2026, 3, 15))
        val report = ReportsLogic.buildReport(entries, categories, march, ist)

        assertEquals("March 2026", report.periodLabel)
        assertEquals(31_000L, report.totalSpentPaise)        // ₹50 + ₹260 = ₹310
        assertEquals(150_000L, report.totalIncomePaise)      // ₹1,500
        assertEquals(5_000L, report.spentByUpiPaise)         // ₹50
        assertEquals(26_000L, report.spentByCashPaise)       // ₹260
        assertEquals(1_000L, report.dailyAveragePaise)       // ₹310 / 31 days = ₹10/day
        assertEquals(10_000L, report.previousPeriodSpentPaise) // ₹100 in Feb
        assertEquals(21_000L, report.comparisonDeltaPaise)
        assertEquals("₹210.00 more than last month", report.comparisonText)
        assertEquals(listOf("Grocery", "Tea and Snacks"), report.categoryBreakdown.map { it.categoryName })
    }

    @Test
    fun weekReportComparesAgainstPreviousMondayToSunday() {
        val entries = listOf(
            // Previous week Sunday 23:59
            tx("p1", TransactionType.DEBIT, 30_000L, AccountType.CASH, 2026, 12, 20, 23, 59, 0, 0, "cat_food"),
            // Current week Monday 00:00
            tx("c1", TransactionType.DEBIT, 50_000L, AccountType.UPI, 2026, 12, 21, 0, 0, 0, 0, "cat_food"),
        )

        val currentWeek = PeriodWindow.forDate(ReportPeriodType.WEEK, LocalDate.of(2026, 12, 25))
        val report = ReportsLogic.buildReport(entries, categories, currentWeek, ist)

        assertEquals(LocalDate.of(2026, 12, 21), report.window.startDate)
        assertEquals(LocalDate.of(2026, 12, 27), report.window.endDate)
        assertEquals(50_000L, report.totalSpentPaise)
        assertEquals(30_000L, report.previousPeriodSpentPaise)
        assertEquals("₹200.00 more than last week", report.comparisonText)
        assertEquals(7, report.chartBuckets.size)
        assertEquals(50_000L, report.chartBuckets[0].spentPaise) // Monday
    }

    @Test
    fun historyFilterMatchesNoteAccountCategoryTypeAndGroupsByDate() {
        val entries = listOf(
            tx("1", TransactionType.DEBIT, 2_000L, AccountType.CASH, 2026, 12, 25, 10, 0, categoryId = "cat_tea_snacks", note = "Evening Tea"),
            tx("2", TransactionType.DEBIT, 15_000L, AccountType.UPI, 2026, 12, 25, 13, 0, categoryId = "cat_food", note = "Lunch"),
            tx("3", TransactionType.TRANSFER, 30_000L, AccountType.UPI, 2026, 12, 24, 18, 0, toAccount = AccountType.CASH, note = "ATM"),
        )

        val teaSearch = ReportsLogic.filterAndGroupTransactions(entries, HistoryFilter(query = "tea"), ist)
        assertEquals(1, teaSearch.size)
        assertEquals(listOf("1"), teaSearch.first().entries.map { it.id })

        // Account filter CASH should include the UPI -> Cash transfer too!
        val cashOnly = ReportsLogic.filterAndGroupTransactions(entries, HistoryFilter(account = AccountType.CASH), ist)
        assertEquals(2, cashOnly.size)
        assertEquals(LocalDate.of(2026, 12, 25), cashOnly[0].date)
        assertEquals(2_000L, cashOnly[0].totalSpentPaise)
        assertEquals(LocalDate.of(2026, 12, 24), cashOnly[1].date)
        assertEquals(0L, cashOnly[1].totalSpentPaise)

        val categoryOnly = ReportsLogic.filterAndGroupTransactions(entries, HistoryFilter(categoryId = "cat_food"), ist)
        assertEquals(listOf("2"), categoryOnly.flatMap { it.entries }.map { it.id })

        val transferOnly = ReportsLogic.filterAndGroupTransactions(entries, HistoryFilter(type = TransactionType.TRANSFER), ist)
        assertEquals(listOf("3"), transferOnly.flatMap { it.entries }.map { it.id })
    }

    @Test
    fun customAndYearReportsWorkWithShiftAndChartBuckets() {
        val entries = listOf(
            tx("y1", TransactionType.DEBIT, 10_000L, AccountType.UPI, 2026, 1, 1, 0, 0, 0, 0, "cat_study"),
            tx("y2", TransactionType.DEBIT, 20_000L, AccountType.CASH, 2026, 12, 31, 23, 59, 59, 999, "cat_fun"),
            tx("yPrev", TransactionType.DEBIT, 40_000L, AccountType.UPI, 2025, 6, 15, 12, 0, 0, 0, "cat_other"),
        )
        val year = PeriodWindow.forDate(ReportPeriodType.YEAR, LocalDate.of(2026, 6, 1))
        val yearReport = ReportsLogic.buildReport(entries, categories, year, ist)
        assertEquals(30_000L, yearReport.totalSpentPaise)
        assertEquals("₹100.00 less than last year", yearReport.comparisonText)
        assertEquals(12, yearReport.chartBuckets.size)
        assertEquals(10_000L, yearReport.chartBuckets[0].spentPaise)
        assertEquals(20_000L, yearReport.chartBuckets[11].spentPaise)

        val custom = PeriodWindow(ReportPeriodType.CUSTOM, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22))
        val prevCustom = custom.previousWindow()
        assertEquals(LocalDate.of(2026, 12, 17), prevCustom.startDate)
        assertEquals(LocalDate.of(2026, 12, 19), prevCustom.endDate)
        val sameReport = ReportsLogic.buildReport(emptyList(), categories, custom, ist)
        assertTrue(sameReport.comparisonText.startsWith("Same as"))
    }

    private fun tx(
        id: String,
        type: TransactionType,
        amountPaise: Long,
        account: AccountType,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
        milli: Int = 0,
        categoryId: String? = null,
        note: String? = null,
        toAccount: AccountType? = null,
    ): ExpenseTransaction {
        val ms = LocalDateTime.of(year, month, day, hour, minute, second, milli * 1_000_000)
            .atZone(ist)
            .toInstant()
            .toEpochMilli()
        return ExpenseTransaction(
            id = id,
            type = type,
            amountPaise = amountPaise,
            account = account,
            toAccount = toAccount,
            categoryId = categoryId,
            note = note,
            dateTimeMillis = ms,
            createdAtMillis = ms,
            updatedAtMillis = ms,
        )
    }
}
