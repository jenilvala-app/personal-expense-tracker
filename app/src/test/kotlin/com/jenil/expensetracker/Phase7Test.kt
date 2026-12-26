package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.CsvExporter
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.services.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class Phase7Test {

    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun csvExportIncludesDateRangeEscapesFieldsAndPreservesDeletedCategoryNames() {
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        repo.ensureDefaultCategories()
        val customCat = repo.addCategory("Coffee Shop")
        val insideMs = LocalDateTime.of(2026, 12, 10, 14, 30).atZone(ist).toInstant().toEpochMilli()
        val outsideMs = LocalDateTime.of(2026, 11, 30, 23, 59).atZone(ist).toInstant().toEpochMilli()

        repo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 12_550L,
            account = AccountType.UPI,
            dateTimeMillis = insideMs,
            categoryId = customCat.id,
            note = "=SUM(A1), \"special\"",
        )
        repo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 5_000L,
            account = AccountType.CASH,
            dateTimeMillis = outsideMs,
            categoryId = "cat_food",
            note = "old",
        )

        // Delete the category — old entry MUST keep "Coffee Shop" in CSV!
        repo.deleteCategory(customCat.id)
        assertFalse(repo.listCategories(includeDeleted = false).any { it.id == customCat.id })

        val csv = CsvExporter.export(
            transactions = repo.listTransactions(includeDeleted = false),
            allCategoriesIncludingDeleted = repo.listCategories(includeDeleted = true),
            startDate = LocalDate.of(2026, 12, 1),
            endDate = LocalDate.of(2026, 12, 31),
            zone = ist,
        )
        val lines = csv.trimEnd('\r', '\n').split("\r\n")
        assertEquals(2, lines.size)
        assertEquals("Date,Time,Type,Amount (INR),Account,To Account,Category,Note,Location", lines[0])
        assertTrue(lines[1].contains("2026-12-10,14:30,Spend,125.50,UPI,,Coffee Shop,"))
        assertTrue(lines[1].contains("\"'=SUM(A1), \"\"special\"\"\""))
    }

    @Test
    fun categoryRenameUpdatesNameWhileKeepingId() {
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        repo.ensureDefaultCategories()
        val created = repo.addCategory("Snacks")
        val renamed = repo.renameCategory(created.id, "Evening Snacks")
        assertEquals(created.id, renamed.id)
        assertEquals("Evening Snacks", repo.listCategories().first { it.id == created.id }.name)
    }

    @Test
    fun reminderSchedulesTodayIfFutureElseTomorrow() {
        val beforeNine = LocalDateTime.of(2026, 12, 25, 20, 30)
        val sameDayMillis = ReminderScheduler.nextTriggerMillis(21, 0, beforeNine, ist)
        val sameDay = Instant.ofEpochMilli(sameDayMillis).atZone(ist).toLocalDateTime()
        assertEquals(LocalDateTime.of(2026, 12, 25, 21, 0), sameDay)

        val afterNine = LocalDateTime.of(2026, 12, 25, 21, 0)
        val nextDayMillis = ReminderScheduler.nextTriggerMillis(21, 0, afterNine, ist)
        val nextDay = Instant.ofEpochMilli(nextDayMillis).atZone(ist).toLocalDateTime()
        assertEquals(LocalDateTime.of(2026, 12, 26, 21, 0), nextDay)
    }
}
