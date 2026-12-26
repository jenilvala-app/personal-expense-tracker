package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.ExpenseStorage
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class MoneyRulesTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    /**
     * Required Phase 2 acceptance test from Section 7:
     * Opening UPI ₹1,000 and Cash ₹500.
     * Credit ₹2,000 to UPI.
     * Transfer ₹300 from UPI to Cash.
     * Spend ₹50 cash.
     * Result: UPI ₹2,700, Cash ₹750, total ₹3,450, spent ₹50.
     */
    @Test
    fun requiredPhase2BalanceScenario() {
        val repo = newInMemoryRepo()
        val now = 1_700_000_000_000L

        repo.addTransaction(TransactionType.OPENING, 100_000L, AccountType.UPI, now)
        repo.addTransaction(TransactionType.OPENING, 50_000L, AccountType.CASH, now)
        repo.addTransaction(TransactionType.CREDIT, 200_000L, AccountType.UPI, now)
        repo.addTransaction(
            type = TransactionType.TRANSFER,
            amountPaise = 30_000L,
            account = AccountType.UPI,
            toAccount = AccountType.CASH,
            dateTimeMillis = now,
        )
        repo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 5_000L,
            account = AccountType.CASH,
            categoryId = "cat_tea_snacks",
            note = "tea",
            dateTimeMillis = now,
        )

        val summary = repo.calculateBalances()
        assertEquals(270_000L, summary.upiBalancePaise)
        assertEquals(75_000L, summary.cashBalancePaise)
        assertEquals(345_000L, summary.totalBalancePaise)
        assertEquals(5_000L, summary.totalSpentPaise)
        assertEquals(200_000L, summary.totalIncomePaise)

        assertEquals("₹2,700.00", MoneyRules.formatInr(summary.upiBalancePaise))
        assertEquals("₹750.00", MoneyRules.formatInr(summary.cashBalancePaise))
        assertEquals("₹3,450.00", MoneyRules.formatInr(summary.totalBalancePaise))
        assertEquals("₹50.00", MoneyRules.formatInr(summary.totalSpentPaise))
    }

    @Test
    fun formatInrUsesIndianGroupingAndHandlesNegativesAndLargeAmounts() {
        assertEquals("₹0.00", MoneyRules.formatInr(0L))
        assertEquals("₹10.50", MoneyRules.formatInr(1_050L))
        assertEquals("₹999.99", MoneyRules.formatInr(99_999L))
        assertEquals("₹1,000.00", MoneyRules.formatInr(100_000L))
        assertEquals("₹1,23,456.00", MoneyRules.formatInr(12_345_600L))
        assertEquals("₹1,00,00,000.00", MoneyRules.formatInr(1_000_000_000L))
        assertEquals("-₹1,23,456.78", MoneyRules.formatInr(-12_345_678L))
        assertEquals("-₹92,23,37,20,36,85,47,758.08", MoneyRules.formatInr(Long.MIN_VALUE))
    }

    @Test
    fun parseRupeesToPaiseIsExactWithoutFloatingPoint() {
        assertEquals(1_050L, MoneyRules.parseRupeesToPaise("10.50"))
        assertEquals(1_050L, MoneyRules.parseRupeesToPaise("10.5"))
        assertEquals(12_345_600L, MoneyRules.parseRupeesToPaise("₹1,23,456"))
        assertEquals(50L, MoneyRules.parseRupeesToPaise(".50"))
        assertEquals(0L, MoneyRules.parseRupeesToPaise("0"))
        assertNull(MoneyRules.parseRupeesToPaise(""))
        assertNull(MoneyRules.parseRupeesToPaise("-10"))
        assertNull(MoneyRules.parseRupeesToPaise("10.123"))
        assertNull(MoneyRules.parseRupeesToPaise("abc"))
        assertNull(MoneyRules.parseRupeesToPaise("99999999999999999999"))
    }

    @Test
    fun negativeBalanceCheckSupportsAddAndEdit() {
        val existing = listOf(
            ExpenseTransaction("1", TransactionType.OPENING, 10_000L, AccountType.CASH, dateTimeMillis = 1, createdAtMillis = 1, updatedAtMillis = 1),
            ExpenseTransaction("2", TransactionType.DEBIT, 4_000L, AccountType.CASH, categoryId = "cat_food", dateTimeMillis = 2, createdAtMillis = 2, updatedAtMillis = 2),
        )
        val tooBig = ExpenseTransaction("3", TransactionType.DEBIT, 6_001L, AccountType.CASH, categoryId = "cat_food", dateTimeMillis = 3, createdAtMillis = 3, updatedAtMillis = 3)
        val exact = ExpenseTransaction("3", TransactionType.DEBIT, 6_000L, AccountType.CASH, categoryId = "cat_food", dateTimeMillis = 3, createdAtMillis = 3, updatedAtMillis = 3)
        val editExisting = existing[1].copy(amountPaise = 10_000L)

        assertTrue(MoneyRules.wouldMakeAccountNegative(existing, tooBig))
        assertFalse(MoneyRules.wouldMakeAccountNegative(existing, exact))
        assertFalse(MoneyRules.wouldMakeAccountNegative(existing, editExisting))
    }

    @Test
    fun dateRangeBoundsIncludeMidnightAndEndOfDay() {
        val day = LocalDate.of(2026, 2, 15) // Sunday
        val dayStart = LocalDateTime.of(2026, 2, 15, 0, 0, 0, 0).atZone(ist).toInstant().toEpochMilli()
        val dayEnd = LocalDateTime.of(2026, 2, 15, 23, 59, 59, 999_000_000).atZone(ist).toInstant().toEpochMilli()
        val prevMs = dayStart - 1L
        val nextMs = dayEnd + 1L

        val dayBounds = MoneyRules.dayRange(day, ist)
        assertTrue(dayBounds.contains(dayStart))
        assertTrue(dayBounds.contains(dayEnd))
        assertFalse(dayBounds.contains(prevMs))
        assertFalse(dayBounds.contains(nextMs))

        // Week is Monday Feb 9 to Sunday Feb 15
        val weekBounds = MoneyRules.weekRange(day, ist)
        val monStart = LocalDateTime.of(2026, 2, 9, 0, 0).atZone(ist).toInstant().toEpochMilli()
        val prevSunEnd = monStart - 1L
        assertTrue(weekBounds.contains(monStart))
        assertTrue(weekBounds.contains(dayEnd))
        assertFalse(weekBounds.contains(prevSunEnd))
        assertFalse(weekBounds.contains(nextMs))

        // Month is Feb 1 to Feb 28 (2026 is not leap year)
        val monthBounds = MoneyRules.monthRange(YearMonth.of(2026, 2), ist)
        val feb1 = LocalDateTime.of(2026, 2, 1, 0, 0).atZone(ist).toInstant().toEpochMilli()
        val feb28End = LocalDateTime.of(2026, 2, 28, 23, 59, 59, 999_000_000).atZone(ist).toInstant().toEpochMilli()
        assertTrue(monthBounds.contains(feb1))
        assertTrue(monthBounds.contains(feb28End))
        assertFalse(monthBounds.contains(feb1 - 1L))
        assertFalse(monthBounds.contains(feb28End + 1L))

        // Year is Jan 1 to Dec 31
        val yearBounds = MoneyRules.yearRange(2026, ist)
        val jan1 = LocalDateTime.of(2026, 1, 1, 0, 0).atZone(ist).toInstant().toEpochMilli()
        val dec31End = LocalDateTime.of(2026, 12, 31, 23, 59, 59, 999_000_000).atZone(ist).toInstant().toEpochMilli()
        assertTrue(yearBounds.contains(jan1))
        assertTrue(yearBounds.contains(dec31End))
        assertFalse(yearBounds.contains(jan1 - 1L))
        assertFalse(yearBounds.contains(dec31End + 1L))
    }

    @Test
    fun deletedEntriesAreExcludedFromBalancesAndFilters() {
        val repo = newInMemoryRepo()
        val t1 = repo.addTransaction(TransactionType.OPENING, 50_000L, AccountType.UPI, 1_000L)
        val t2 = repo.addTransaction(TransactionType.DEBIT, 10_000L, AccountType.UPI, 2_000L, categoryId = "cat_food")
        repo.deleteTransaction(t2.id)

        val summary = repo.calculateBalances()
        assertEquals(50_000L, summary.upiBalancePaise)
        assertEquals(0L, summary.totalSpentPaise)
        assertEquals(listOf(t1.id), repo.listTransactions().map { it.id })
        assertEquals(2, repo.listTransactions(includeDeleted = true).size)

        // Restore (for Undo) brings it back
        repo.restoreTransaction(t2.id)
        assertEquals(40_000L, repo.calculateBalances().upiBalancePaise)
        assertEquals(10_000L, repo.calculateBalances().totalSpentPaise)
    }

    private fun newInMemoryRepo(): ExpenseRepository = ExpenseRepository(InMemoryExpenseStorage())
}

internal class InMemoryExpenseStorage : ExpenseStorage {
    private val tx = linkedMapOf<String, ExpenseTransaction>()
    private val cats = linkedMapOf<String, Category>()
    private val bills = linkedMapOf<String, com.jenil.expensetracker.domain.RecurringBill>()

    override fun upsertTransaction(entry: ExpenseTransaction) {
        tx[entry.id] = entry
    }

    override fun findTransactionById(id: String): ExpenseTransaction? = tx[id]

    override fun getAllTransactions(includeDeleted: Boolean): List<ExpenseTransaction> =
        tx.values
            .filter { includeDeleted || !it.deleted }
            .sortedWith(compareByDescending<ExpenseTransaction> { it.dateTimeMillis }.thenByDescending { it.createdAtMillis }.thenBy { it.id })

    override fun insertCategoryIfAbsent(category: Category) {
        cats.putIfAbsent(category.id, category)
    }

    override fun upsertCategory(category: Category) {
        cats[category.id] = category
    }

    override fun findCategoryById(id: String): Category? = cats[id]

    override fun getAllCategories(includeDeleted: Boolean): List<Category> =
        cats.values.filter { includeDeleted || !it.deleted }

    override fun upsertRecurringBill(bill: com.jenil.expensetracker.domain.RecurringBill) {
        bills[bill.id] = bill
    }

    override fun findRecurringBillById(id: String): com.jenil.expensetracker.domain.RecurringBill? = bills[id]

    override fun getAllRecurringBills(includeDeleted: Boolean): List<com.jenil.expensetracker.domain.RecurringBill> =
        bills.values
            .filter { includeDeleted || !it.deleted }
            .sortedWith(compareBy<com.jenil.expensetracker.domain.RecurringBill> { it.nextDueEpochDay }.thenBy { it.name })

    override fun replaceAllData(
        categories: List<Category>,
        transactions: List<ExpenseTransaction>,
        recurringBills: List<com.jenil.expensetracker.domain.RecurringBill>,
    ) {
        cats.clear()
        tx.clear()
        bills.clear()
        categories.forEach { cats[it.id] = it }
        transactions.forEach { tx[it.id] = it }
        recurringBills.forEach { bills[it.id] = it }
    }
}
