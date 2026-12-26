package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.UserPreferences
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.EntrySuggestions
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.ExpenseController
import com.jenil.expensetracker.features.SaveEntryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class Phase1EntryFeaturesTest {
    @Test
    fun `quickRepeats prefers repeated notes and formats compact rupee labels`() {
        val cats = listOf(
            Category("cat_tea_snacks", "Tea and Snacks", 1L),
            Category("cat_petrol", "Petrol", 1L),
        )
        val txs = listOf(
            tx("1", amount = 2000L, cat = "cat_tea_snacks", note = "Tea", at = 3000L),
            tx("2", amount = 2000L, cat = "cat_tea_snacks", note = "tea", at = 2000L),
            tx("3", amount = 20000L, cat = "cat_petrol", note = "Petrol", at = 4000L),
            tx("4", amount = 99900L, cat = "cat_petrol", note = "Deleted old", at = 5000L, deleted = true),
        )
        val repeats = EntrySuggestions.quickRepeats(txs, TransactionType.DEBIT, cats)
        assertEquals(2, repeats.size)
        assertEquals("₹20 · Tea", repeats[0].label)
        assertEquals("₹200 · Petrol", repeats[1].label)
    }

    @Test
    fun `note and location autocomplete ignore exact duplicate and deleted rows`() {
        val txs = listOf(
            tx("1", note = "Reliance Smart", location = "Reliance Fresh", lat = 21.17, lng = 72.83, at = 3000L),
            tx("2", note = "Auto rickshaw", location = "Station Road", at = 2000L),
            tx("3", note = "Reliance Mart", location = "Reliance Digital", at = 1000L, deleted = true),
        )
        val notes = EntrySuggestions.noteSuggestions(txs, "rel")
        assertEquals(listOf("Reliance Smart"), notes)

        val locs = EntrySuggestions.locationSuggestions(txs, "rel")
        assertEquals(1, locs.size)
        assertEquals("Reliance Fresh", locs[0].locationName)
        assertEquals(21.17, locs[0].latitude ?: 0.0, 0.0001)
    }

    @Test
    fun `wallet adjustment handles shortage, excess, and exact match`() {
        val debit = MoneyRules.computeCashWalletAdjustment(50_000L, 34_000L)
        assertEquals(TransactionType.DEBIT, debit?.type)
        assertEquals(16_000L, debit?.amountPaise)

        val credit = MoneyRules.computeCashWalletAdjustment(50_000L, 62_500L)
        assertEquals(TransactionType.CREDIT, credit?.type)
        assertEquals(12_500L, credit?.amountPaise)

        assertNull(MoneyRules.computeCashWalletAdjustment(50_000L, 50_000L))
    }

    @Test
    fun `reconcileCashBalance adjusts only cash ledger cleanly`() {
        val repo = ExpenseRepository(InMemoryPhase1Storage(), clockMillis = { 1_000L })
        repo.ensureDefaultCategories()
        val prefs = InMemoryPhase1Prefs().apply { setSetupCompleted(true) }
        val today = LocalDate.of(2026, 12, 26)
        val noonMillis = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val controller = ExpenseController(
            repository = repo,
            preferences = prefs,
            zoneProvider = { ZoneOffset.UTC },
            todayProvider = { today },
            nowMillisProvider = { noonMillis },
        )
        controller.completeFirstSetup("1000", "500")

        val res = controller.reconcileCashBalance("340")
        assertTrue(res is SaveEntryResult.Saved)
        assertEquals(100_000L, controller.state.balances.upiBalancePaise)
        assertEquals(34_000L, controller.state.balances.cashBalancePaise)
        assertEquals(16_000L, controller.state.spentTodayPaise)
    }

    private fun tx(
        id: String,
        amount: Long = 1000L,
        cat: String? = "cat_other",
        note: String? = null,
        location: String? = null,
        lat: Double? = null,
        lng: Double? = null,
        at: Long = 1000L,
        deleted: Boolean = false,
    ) = ExpenseTransaction(
        id = id,
        type = TransactionType.DEBIT,
        amountPaise = amount,
        account = AccountType.UPI,
        categoryId = cat,
        note = note,
        dateTimeMillis = at,
        createdAtMillis = at,
        updatedAtMillis = at,
        deleted = deleted,
        locationName = location,
        latitude = lat,
        longitude = lng,
    )
}

private class InMemoryPhase1Storage : com.jenil.expensetracker.data.ExpenseStorage {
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

private class InMemoryPhase1Prefs : UserPreferences {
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
}
