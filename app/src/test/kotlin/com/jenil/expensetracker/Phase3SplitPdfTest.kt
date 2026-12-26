package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.ExpenseStorage
import com.jenil.expensetracker.data.UserPreferences
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BackupCodec
import com.jenil.expensetracker.domain.BackupParseResult
import com.jenil.expensetracker.domain.BackupPayload
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
import com.jenil.expensetracker.domain.PeriodWindow
import com.jenil.expensetracker.domain.ReportPeriodType
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.StatementFormatter
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.ExpenseController
import com.jenil.expensetracker.features.SaveEntryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class Phase3SplitPdfTest {
    @Test
    fun `split expense counts personal share in reports and settles cleanly into UPI`() {
        val today = LocalDate.of(2026, 12, 26)
        val noon = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val repo = ExpenseRepository(InMemoryPhase3Storage(), clockMillis = { noon })
        repo.ensureDefaultCategories()
        val prefs = InMemoryPhase3Prefs().apply { setSetupCompleted(true) }
        val controller = ExpenseController(
            repository = repo,
            preferences = prefs,
            zoneProvider = { ZoneOffset.UTC },
            todayProvider = { today },
            nowMillisProvider = { noon },
        )
        controller.completeFirstSetup("2000", "0")

        // Paid ₹1200 dinner on UPI, friends owe ₹800 -> personal share ₹400
        val saved = controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "1200",
            account = AccountType.UPI,
            toAccount = null,
            categoryId = "cat_food",
            note = "Team dinner",
            dateTimeMillis = noon,
            splitOwedRaw = "800",
        )
        assertTrue(saved is SaveEntryResult.Saved)
        val entry = (saved as SaveEntryResult.Saved).entry

        assertEquals(80_000L, controller.state.balances.upiBalancePaise)
        assertEquals(40_000L, controller.state.spentTodayPaise)
        assertEquals(80_000L, controller.state.pendingSplitOwedPaise)
        assertEquals(1, controller.state.pendingSplitCount)

        val report = ReportsLogic.buildReport(
            controller.state.transactions,
            controller.state.allCategories,
            PeriodWindow.forDate(ReportPeriodType.MONTH, today),
            ZoneOffset.UTC,
        )
        assertEquals(40_000L, report.totalSpentPaise)

        val pendingList = ReportsLogic.filterAndGroupTransactions(
            controller.state.transactions,
            HistoryFilter(pendingSplitOnly = true),
            ZoneOffset.UTC,
        )
        assertEquals(1, pendingList.size)

        // Settle into UPI -> +₹800 credit recorded, pending owed resets to 0
        assertTrue(controller.settleSplit(entry.id, AccountType.UPI))
        assertEquals(160_000L, controller.state.balances.upiBalancePaise)
        assertEquals(0L, controller.state.pendingSplitOwedPaise)
        assertEquals(0, controller.state.pendingSplitCount)
        assertTrue(controller.getEntryById(entry.id)?.splitSettled == true)
    }

    @Test
    fun `backup codec roundtrips split fields and stays backward compatible`() {
        val tx = ExpenseTransaction(
            id = "split_1",
            type = TransactionType.DEBIT,
            amountPaise = 90_000L,
            account = AccountType.UPI,
            categoryId = "cat_food",
            note = "Lunch",
            dateTimeMillis = 1_798_286_400_000L,
            createdAtMillis = 1_798_286_400_000L,
            updatedAtMillis = 1_798_286_400_000L,
            splitOwedPaise = 60_000L,
            splitSettled = false,
        )
        val encoded = BackupCodec.encode(BackupPayload(updatedAtMillis = 100L, categories = emptyList(), transactions = listOf(tx)))
        val decoded = BackupCodec.decode(encoded) as BackupParseResult.Ok
        assertEquals(60_000L, decoded.payload.transactions.first().splitOwedPaise)
        assertFalse(decoded.payload.transactions.first().splitSettled)

        // Old backup JSON without split keys decodes cleanly with 0L / false defaults
        val legacyJson = """{"schema_version":3,"updated_at":100,"categories":[],"transactions":[{"id":"old_1","type":"debit","amount_paise":10000,"account":"cash","to_account":null,"category_id":"cat_other","note":"Tea","date_time":1798286400000,"created_at":1798286400000,"updated_at":1798286400000,"deleted":false,"receipt_photo_name":null,"location_name":null,"latitude":null,"longitude":null}]}"""
        val legacyDecoded = BackupCodec.decode(legacyJson) as BackupParseResult.Ok
        assertEquals(0L, legacyDecoded.payload.transactions.first().splitOwedPaise)
        assertFalse(legacyDecoded.payload.transactions.first().splitSettled)
    }

    @Test
    fun `statement formatter builds accurate PDF statement summary and rows`() {
        val day = LocalDate.of(2026, 12, 26)
        val ts = day.atTime(14, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val txs = listOf(
            ExpenseTransaction(
                id = "t1",
                type = TransactionType.DEBIT,
                amountPaise = 120_000L,
                account = AccountType.UPI,
                categoryId = "cat_food",
                note = "Dinner",
                dateTimeMillis = ts,
                createdAtMillis = ts,
                updatedAtMillis = ts,
                splitOwedPaise = 80_000L,
            ),
            ExpenseTransaction(
                id = "t2",
                type = TransactionType.CREDIT,
                amountPaise = 50_000L,
                account = AccountType.CASH,
                note = "Refund",
                dateTimeMillis = ts,
                createdAtMillis = ts,
                updatedAtMillis = ts,
            ),
        )
        val cats = listOf(Category("cat_food", "Food", ts))
        val doc = StatementFormatter.buildStatement(txs, cats, day.withDayOfMonth(1), day, ts, ZoneOffset.UTC)
        assertEquals(2, doc.entryCount)
        assertEquals("₹400.00", doc.totalSpentText)
        assertEquals("₹500.00", doc.totalIncomeText)
        assertTrue(doc.rows.first().detailText.contains("Split: ₹800.00 owed"))
    }
}

private class InMemoryPhase3Storage : ExpenseStorage {
    private val txs = linkedMapOf<String, ExpenseTransaction>()
    private val cats = linkedMapOf<String, Category>()
    override fun upsertTransaction(entry: ExpenseTransaction) { txs[entry.id] = entry }
    override fun findTransactionById(id: String) = txs[id]
    override fun getAllTransactions(includeDeleted: Boolean) =
        txs.values.filter { includeDeleted || !it.deleted }.sortedByDescending { it.dateTimeMillis }
    override fun insertCategoryIfAbsent(category: Category) { cats.putIfAbsent(category.id, category) }
    override fun upsertCategory(category: Category) { cats[category.id] = category }
    override fun findCategoryById(id: String) = cats[id]
    override fun getAllCategories(includeDeleted: Boolean) = cats.values.filter { includeDeleted || !it.deleted }
    override fun replaceAllData(categories: List<Category>, transactions: List<ExpenseTransaction>) {
        cats.clear(); categories.forEach { cats[it.id] = it }
        txs.clear(); transactions.forEach { txs[it.id] = it }
    }
}

private class InMemoryPhase3Prefs : UserPreferences {
    private var setup = false
    private var lastAcc = AccountType.UPI
    private var mode = AccountMode.GUEST
    private var email: String? = null
    private var auth = false
    private var backupAt: Long? = null
    private var unsynced = false
    private var err: String? = null
    private var rem = false
    private var remH = 21
    private var remM = 0
    private var lock = false
    private var hidden = false
    private var budget: Long? = null
    override fun isSetupCompleted() = setup
    override fun setSetupCompleted(completed: Boolean) { setup = completed }
    override fun getLastUsedAccount() = lastAcc
    override fun setLastUsedAccount(account: AccountType) { lastAcc = account }
    override fun getAccountMode() = mode
    override fun setAccountMode(mode: AccountMode) { this.mode = mode }
    override fun getSignedInEmail() = email
    override fun setSignedInEmail(email: String?) { this.email = email }
    override fun isDriveAuthorized() = auth
    override fun setDriveAuthorized(authorized: Boolean) { auth = authorized }
    override fun getLastBackupAtMillis() = backupAt
    override fun setLastBackupAtMillis(timestampMillis: Long?) { backupAt = timestampMillis }
    override fun hasUnsyncedChanges() = unsynced
    override fun setHasUnsyncedChanges(unsynced: Boolean) { this.unsynced = unsynced }
    override fun getLastBackupError() = err
    override fun setLastBackupError(error: String?) { err = error }
    override fun isReminderEnabled() = rem
    override fun setReminderEnabled(enabled: Boolean) { rem = enabled }
    override fun getReminderHour() = remH
    override fun getReminderMinute() = remM
    override fun setReminderTime(hour: Int, minute: Int) { remH = hour; remM = minute }
    override fun isAppLockEnabled() = lock
    override fun setAppLockEnabled(enabled: Boolean) { lock = enabled }
    override fun isBalancesHidden() = hidden
    override fun setBalancesHidden(hidden: Boolean) { this.hidden = hidden }
    override fun getMonthlyBudgetPaise() = budget
    override fun setMonthlyBudgetPaise(budgetPaise: Long?) { budget = budgetPaise }
}
