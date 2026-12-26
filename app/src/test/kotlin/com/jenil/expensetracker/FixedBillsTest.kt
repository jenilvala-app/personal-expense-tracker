package com.jenil.expensetracker

import com.jenil.expensetracker.data.DatabaseContract
import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BACKUP_SCHEMA_VERSION
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupMerger
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.PeriodWindow
import com.jenil.expensetracker.domain.RecurringBill
import com.jenil.expensetracker.domain.RecurringBillRules
import com.jenil.expensetracker.domain.ReportPeriodType
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FixedBillsTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun monthlyEquivalentAndDueAdvancementWorkAcrossIntervalsAndMonthEnds() {
        val elec = RecurringBill(
            id = "b-elec",
            name = "Electricity bill",
            amountPaise = 240_000L, // ₹2,400 every 2 months
            account = AccountType.UPI,
            categoryId = "cat_recharge_bills",
            repeatMonths = 2,
            nextDueEpochDay = LocalDate.of(2026, 12, 31).toEpochDay(),
            updatedAtMillis = 100L,
        )
        assertEquals(120_000L, RecurringBillRules.monthlyEquivalentPaise(elec))
        assertEquals("Every 2 months", RecurringBillRules.frequencyLabel(elec.repeatMonths))

        val next = LocalDate.ofEpochDay(
            RecurringBillRules.nextDueAfterPaying(elec.nextDueEpochDay, elec.repeatMonths),
        )
        assertEquals(LocalDate.of(2027, 2, 28), next)

        val odd = elec.copy(amountPaise = 10_001L, repeatMonths = 3)
        assertEquals(3_334L, RecurringBillRules.monthlyEquivalentPaise(odd))

        assertEquals("Overdue by 2d", RecurringBillRules.dueStatusLabel(elec, LocalDate.of(2027, 1, 2)))
        assertEquals("Due today", RecurringBillRules.dueStatusLabel(elec, LocalDate.of(2026, 12, 31)))
        assertEquals("Due tomorrow", RecurringBillRules.dueStatusLabel(elec, LocalDate.of(2026, 12, 30)))
        assertEquals("Due in 5d", RecurringBillRules.dueStatusLabel(elec, LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun markRecurringBillPaidAddsDebitTransactionAndAdvancesNextDue() {
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 1_000L })
        repo.ensureDefaultCategories()
        val openingMs = LocalDateTime.of(2026, 12, 1, 9, 0).atZone(ist).toInstant().toEpochMilli()
        repo.addTransaction(TransactionType.OPENING, 500_000L, AccountType.UPI, openingMs)

        val bill = repo.addRecurringBill(
            name = "Electricity bill",
            amountPaise = 180_000L,
            account = AccountType.UPI,
            categoryId = "cat_recharge_bills",
            repeatMonths = 2,
            nextDueEpochDay = LocalDate.of(2026, 12, 15).toEpochDay(),
            note = "Home meter",
        )
        val paidMs = LocalDateTime.of(2026, 12, 15, 11, 30).atZone(ist).toInstant().toEpochMilli()
        val (tx, updatedBill) = repo.markRecurringBillPaid(bill.id, paidMs)

        assertEquals(TransactionType.DEBIT, tx.type)
        assertEquals(180_000L, tx.amountPaise)
        assertEquals("cat_recharge_bills", tx.categoryId)
        assertEquals("Home meter", tx.note)
        assertEquals(320_000L, repo.calculateBalances().upiBalancePaise)
        assertEquals(LocalDate.of(2027, 2, 15).toEpochDay(), updatedBill.nextDueEpochDay)
    }

    @Test
    fun backupV2DecodesWithoutRecurringBillsAndV3MergesDeletionsSafely() {
        val v2Json = """
            {
              "schema_version": 2,
              "updated_at": 1000,
              "categories": [{"id":"cat_grocery","name":"Grocery","updated_at":100,"deleted":false}],
              "transactions": []
            }
        """.trimIndent()
        val parsedV2 = BackupCodec.decode(v2Json)
        assertTrue(parsedV2 is BackupParseResult.Ok)
        assertTrue((parsedV2 as BackupParseResult.Ok).payload.recurringBills.isEmpty())

        val bill = RecurringBill(
            id = "bill-1",
            name = "Grocery \"monthly\"",
            amountPaise = 300_000L,
            account = AccountType.UPI,
            categoryId = "cat_grocery",
            repeatMonths = 1,
            nextDueEpochDay = LocalDate.of(2027, 1, 5).toEpochDay(),
            note = "DMart",
            updatedAtMillis = 500L,
            deleted = false,
        )
        val v3Payload = BackupPayload(
            schemaVersion = BACKUP_SCHEMA_VERSION,
            updatedAtMillis = 1_000L,
            categories = DefaultCategories.seed(100L),
            transactions = emptyList(),
            recurringBills = listOf(bill),
        )
        val encoded = BackupCodec.encode(v3Payload)
        val decoded = BackupCodec.decode(encoded)
        assertTrue(decoded is BackupParseResult.Ok)
        assertEquals(v3Payload, (decoded as BackupParseResult.Ok).payload)

        // Newer tombstone beats older active bill on merge (deletion never resurrects).
        val deletedRemote = v3Payload.copy(
            recurringBills = listOf(bill.copy(deleted = true, updatedAtMillis = 900L)),
        )
        val merged = BackupMerger.merge(local = v3Payload, remote = deletedRemote, mergedAtMillis = 1_200L)
        assertTrue(merged.recurringBills.single().deleted)
        assertEquals(3, DatabaseContract.DATABASE_VERSION)
    }

    @Test
    fun reportsComputesCategoryPercentagesCountsAndFixedBillsSplit() {
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 100L })
        repo.ensureDefaultCategories()
        val d1 = LocalDateTime.of(2026, 12, 10, 10, 0).atZone(ist).toInstant().toEpochMilli()
        val d2 = LocalDateTime.of(2026, 12, 12, 12, 0).atZone(ist).toInstant().toEpochMilli()
        val d3 = LocalDateTime.of(2026, 12, 14, 15, 0).atZone(ist).toInstant().toEpochMilli()
        repo.addTransaction(TransactionType.DEBIT, 200_000L, AccountType.UPI, d1, categoryId = "cat_recharge_bills", note = "Electricity")
        repo.addTransaction(TransactionType.DEBIT, 150_000L, AccountType.UPI, d2, categoryId = "cat_grocery", note = "Grocery 1")
        repo.addTransaction(TransactionType.DEBIT, 50_000L, AccountType.CASH, d3, categoryId = "cat_grocery", note = "Grocery 2")

        val report = ReportsLogic.buildReport(
            transactions = repo.listTransactions(),
            categories = repo.listCategories(),
            window = PeriodWindow.forDate(ReportPeriodType.MONTH, LocalDate.of(2026, 12, 1)),
            zone = ist,
        )
        assertEquals(2, report.categoryBreakdown.size)
        assertEquals(50, report.categoryBreakdown[0].percent)
        assertEquals(50, report.categoryBreakdown[1].percent)
        val groceryRow = report.categoryBreakdown.first { it.categoryId == "cat_grocery" }
        assertEquals(2, groceryRow.entryCount)

        val bills = listOf(
            RecurringBill("b1", "Electricity", 240_000L, AccountType.UPI, "cat_recharge_bills", 2, LocalDate.of(2026, 12, 25).toEpochDay(), updatedAtMillis = 1L),
            RecurringBill("b2", "Grocery", 360_000L, AccountType.UPI, "cat_grocery", 1, LocalDate.of(2026, 12, 30).toEpochDay(), updatedAtMillis = 1L),
        )
        val summary = ReportsLogic.buildFixedBillsSummary(
            bills = bills,
            categories = repo.listCategories(),
            today = LocalDate.of(2026, 12, 26),
        )
        assertEquals(2, summary.totalActiveBills)
        assertEquals(480_000L, summary.monthlyEquivalentPaise) // ₹1,200 + ₹3,600
        assertEquals(1, summary.dueNowCount)
        assertEquals(1, summary.upcomingCount)
        assertEquals("cat_grocery", summary.categoryBreakdown[0].categoryId)
        assertEquals(75, summary.categoryBreakdown[0].percent)
        assertEquals(25, summary.categoryBreakdown[1].percent)
    }

    @Test
    fun variableBillAllowsDifferentActualAmountsEachCycle() {
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { 500L })
        repo.ensureDefaultCategories()
        val openingMs = LocalDateTime.of(2026, 12, 1, 9, 0).atZone(ist).toInstant().toEpochMilli()
        repo.addTransaction(TransactionType.OPENING, 1_000_000L, AccountType.UPI, openingMs)

        // Variable electricity bill created with blank/0 amount.
        val bill = repo.addRecurringBill(
            name = "Electricity bill",
            amountPaise = 0L,
            account = AccountType.UPI,
            categoryId = "cat_recharge_bills",
            repeatMonths = 1,
            nextDueEpochDay = LocalDate.of(2026, 12, 5).toEpochDay(),
        )
        assertEquals(0L, bill.amountPaise)

        // Month 1: actual bill is ₹2,120.
        val month1Ms = LocalDateTime.of(2026, 12, 5, 10, 0).atZone(ist).toInstant().toEpochMilli()
        val (tx1, after1) = repo.markRecurringBillPaid(
            id = bill.id,
            paidAtMillis = month1Ms,
            actualAmountPaise = 212_000L,
            updateUsualAmount = true,
        )
        assertEquals(212_000L, tx1.amountPaise)
        assertEquals(212_000L, after1.amountPaise) // remembered as last bill
        assertEquals(LocalDate.of(2027, 1, 5).toEpochDay(), after1.nextDueEpochDay)

        // Month 2: different unit usage -> actual bill is ₹1,845.
        val month2Ms = LocalDateTime.of(2027, 1, 5, 10, 0).atZone(ist).toInstant().toEpochMilli()
        val (tx2, after2) = repo.markRecurringBillPaid(
            id = bill.id,
            paidAtMillis = month2Ms,
            actualAmountPaise = 184_500L,
            updateUsualAmount = true,
        )
        assertEquals(184_500L, tx2.amountPaise)
        assertEquals(184_500L, after2.amountPaise)
        assertEquals(LocalDate.of(2027, 2, 5).toEpochDay(), after2.nextDueEpochDay)
        assertEquals(396_500L, repo.calculateBalances().totalSpentPaise)
        assertEquals(603_500L, repo.calculateBalances().upiBalancePaise)
    }
}
