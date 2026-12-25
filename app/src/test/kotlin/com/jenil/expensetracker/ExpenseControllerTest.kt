package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.UserPreferences
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.ExpenseController
import com.jenil.expensetracker.features.SaveEntryResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ExpenseControllerTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 25)

    @Test
    fun firstSetupSavesOpeningBalancesAndRemembersCompletion() {
        val prefs = InMemoryUserPreferences()
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val controller = ExpenseController(
            repository = repo,
            preferences = prefs,
            zoneProvider = { ist },
            todayProvider = { today },
            nowMillisProvider = { LocalDateTime.of(2026, 12, 25, 10, 0).atZone(ist).toInstant().toEpochMilli() },
        )

        val err = controller.completeFirstSetup("1000", "500.50")
        assertNull(err)
        assertTrue(controller.state.setupCompleted)
        assertEquals(100_000L, controller.state.balances.upiBalancePaise)
        assertEquals(50_050L, controller.state.balances.cashBalancePaise)
        assertEquals(150_050L, controller.state.balances.totalBalancePaise)
        assertEquals(0L, controller.state.spentTodayPaise)
    }

    @Test
    fun saveEntryRemembersLastUsedAccountAndComputesSpentToday() {
        val prefs = InMemoryUserPreferences()
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val todayMs = LocalDateTime.of(2026, 12, 25, 18, 30).atZone(ist).toInstant().toEpochMilli()
        val yesterdayMs = LocalDateTime.of(2026, 12, 24, 23, 59).atZone(ist).toInstant().toEpochMilli()
        val controller = ExpenseController(
            repository = repo,
            preferences = prefs,
            zoneProvider = { ist },
            todayProvider = { today },
            nowMillisProvider = { todayMs },
        )

        controller.completeFirstSetup("2000", "1000")
        val saveToday = controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "50",
            account = AccountType.CASH,
            toAccount = null,
            categoryId = "cat_tea_snacks",
            note = "tea",
            dateTimeMillis = todayMs,
        )
        assertTrue(saveToday is SaveEntryResult.Saved)
        assertEquals(AccountType.CASH, controller.state.lastUsedAccount)

        // Forgotten spend from yesterday counts toward Cash balance but NOT spentToday
        controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "120",
            account = AccountType.CASH,
            toAccount = null,
            categoryId = "cat_food",
            note = "dinner",
            dateTimeMillis = yesterdayMs,
        )
        assertEquals(83_000L, controller.state.balances.cashBalancePaise)
        assertEquals(5_000L, controller.state.spentTodayPaise)
    }

    @Test
    fun negativeBalanceWarnsFirstThenAllowsSaving() {
        val prefs = InMemoryUserPreferences()
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val nowMs = LocalDateTime.of(2026, 12, 25, 12, 0).atZone(ist).toInstant().toEpochMilli()
        val controller = ExpenseController(repo, prefs, { ist }, { today }, { nowMs })
        controller.completeFirstSetup("0", "50")

        val warn = controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "80",
            account = AccountType.CASH,
            toAccount = null,
            categoryId = "cat_travel",
            note = "auto",
            dateTimeMillis = nowMs,
            allowNegative = false,
        )
        assertTrue(warn is SaveEntryResult.ConfirmNegative)
        assertEquals(-3_000L, (warn as SaveEntryResult.ConfirmNegative).resultingBalancePaise)

        val forced = controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "80",
            account = AccountType.CASH,
            toAccount = null,
            categoryId = "cat_travel",
            note = "auto",
            dateTimeMillis = nowMs,
            allowNegative = true,
        )
        assertTrue(forced is SaveEntryResult.Saved)
        assertEquals(-3_000L, controller.state.balances.cashBalancePaise)
    }

    @Test
    fun deleteAndUndoRestoresEntryAndBalances() {
        val prefs = InMemoryUserPreferences()
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val nowMs = LocalDateTime.of(2026, 12, 25, 12, 0).atZone(ist).toInstant().toEpochMilli()
        val controller = ExpenseController(repo, prefs, { ist }, { today }, { nowMs })
        controller.completeFirstSetup("1000", "500")

        val saved = controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "100",
            account = AccountType.UPI,
            toAccount = null,
            categoryId = "cat_food",
            note = "lunch",
            dateTimeMillis = nowMs,
        ) as SaveEntryResult.Saved
        assertEquals(90_000L, controller.state.balances.upiBalancePaise)

        controller.deleteEntry(saved.entry.id)
        assertEquals(100_000L, controller.state.balances.upiBalancePaise)
        assertEquals(saved.entry.id, controller.state.undoDeletedId)

        controller.undoLastDelete()
        assertEquals(90_000L, controller.state.balances.upiBalancePaise)
        assertNull(controller.state.undoDeletedId)
    }

    @Test
    fun dateFormattingLabelsTodayAndYesterday() {
        val todayMs = LocalDateTime.of(2026, 12, 25, 9, 5).atZone(ist).toInstant().toEpochMilli()
        val yesterdayMs = LocalDateTime.of(2026, 12, 24, 21, 30).atZone(ist).toInstant().toEpochMilli()
        assertEquals("Today, 9:05 AM", DateFormatting.formatEntryTimestamp(todayMs, today, ist))
        assertEquals("Yesterday, 9:30 PM", DateFormatting.formatEntryTimestamp(yesterdayMs, today, ist))
    }

    @Test
    fun guestCanLoginWithGoogleWithoutLosingExistingEntries() {
        val prefs = InMemoryUserPreferences()
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        repo.ensureDefaultCategories()
        val nowMs = LocalDateTime.of(2026, 12, 25, 12, 0).atZone(ist).toInstant().toEpochMilli()
        val controller = ExpenseController(repo, prefs, { ist }, { today }, { nowMs })

        controller.continueAsGuest()
        controller.completeFirstSetup("1000", "500")
        controller.saveEntry(
            editingId = null,
            type = TransactionType.DEBIT,
            amountRaw = "50",
            account = AccountType.CASH,
            toAccount = null,
            categoryId = "cat_tea_snacks",
            note = "tea",
            dateTimeMillis = nowMs,
        )
        assertTrue(controller.state.authState.isGuest)
        assertEquals(45_000L, controller.state.balances.cashBalancePaise)
        val countBefore = controller.state.transactions.size

        // Guest logs in later -> keeps all entries and balances
        controller.completeGoogleLogin(email = "jenil@example.com", driveAuthorized = true)
        assertTrue(controller.state.authState.isGoogleSignedIn)
        assertEquals("jenil@example.com", controller.state.authState.email)
        assertTrue(controller.state.authState.driveAuthorized)
        assertEquals(countBefore, controller.state.transactions.size)
        assertEquals(45_000L, controller.state.balances.cashBalancePaise)

        // Logout clears local data in Phase 6 so another account never inherits it.
        controller.logoutAndClearLocalData()
        assertTrue(controller.state.authState.isGuest)
        assertNull(controller.state.authState.email)
        assertEquals(0, controller.state.transactions.size)
        assertEquals(11, controller.state.categories.size)
    }
}

private class InMemoryUserPreferences : UserPreferences {
    private var completed = false
    private var lastAccount = AccountType.UPI
    private var mode = AccountMode.GUEST
    private var email: String? = null
    private var driveAuthorized = false
    private var lastBackupAt: Long? = null
    private var unsynced = false
    private var backupError: String? = null

    override fun isSetupCompleted(): Boolean = completed
    override fun setSetupCompleted(completed: Boolean) {
        this.completed = completed
    }

    override fun getLastUsedAccount(): AccountType = lastAccount
    override fun setLastUsedAccount(account: AccountType) {
        lastAccount = account
    }

    override fun getAccountMode(): AccountMode = mode
    override fun setAccountMode(mode: AccountMode) {
        this.mode = mode
    }

    override fun getSignedInEmail(): String? = email
    override fun setSignedInEmail(email: String?) {
        this.email = email
    }

    override fun isDriveAuthorized(): Boolean = driveAuthorized
    override fun setDriveAuthorized(authorized: Boolean) {
        this.driveAuthorized = authorized
    }

    override fun getLastBackupAtMillis(): Long? = lastBackupAt
    override fun setLastBackupAtMillis(timestampMillis: Long?) {
        lastBackupAt = timestampMillis
    }

    override fun hasUnsyncedChanges(): Boolean = unsynced
    override fun setHasUnsyncedChanges(unsynced: Boolean) {
        this.unsynced = unsynced
    }

    override fun getLastBackupError(): String? = backupError
    override fun setLastBackupError(error: String?) {
        backupError = error
    }

    private var reminderEnabled = false
    private var reminderHour = 21
    private var reminderMinute = 0
    private var appLockEnabled = false

    override fun isReminderEnabled(): Boolean = reminderEnabled
    override fun setReminderEnabled(enabled: Boolean) {
        reminderEnabled = enabled
    }

    override fun getReminderHour(): Int = reminderHour
    override fun getReminderMinute(): Int = reminderMinute
    override fun setReminderTime(hour: Int, minute: Int) {
        reminderHour = hour
        reminderMinute = minute
    }

    override fun isAppLockEnabled(): Boolean = appLockEnabled
    override fun setAppLockEnabled(enabled: Boolean) {
        appLockEnabled = enabled
    }
}
