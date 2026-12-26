package com.jenil.expensetracker.features

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.UserPreferences
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.AuthState
import com.jenil.expensetracker.domain.BalanceSummary
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

/** Snapshot of state consumed by Home, First Setup, and Add/Edit screens. */
data class ExpenseUiState(
    val setupCompleted: Boolean = false,
    val authState: AuthState = AuthState(),
    val lastUsedAccount: AccountType = AccountType.UPI,
    val balances: BalanceSummary = BalanceSummary(0L, 0L, 0L, 0L, 0L),
    val spentTodayPaise: Long = 0L,
    val transactions: List<ExpenseTransaction> = emptyList(),
    val recentTransactions: List<ExpenseTransaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val allCategories: List<Category> = emptyList(),
    val undoDeletedId: String? = null,
    val undoMessage: String? = null,
    val isSyncing: Boolean = false,
    val lastBackupAtMillis: Long? = null,
    val lastBackupError: String? = null,
    val hasUnsyncedChanges: Boolean = false,
    val localChangeVersion: Long = 0L,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0,
    val appLockEnabled: Boolean = false,
    val balancesHidden: Boolean = false,
    val monthlyBudgetPaise: Long? = null,
    val currentMonthSpentPaise: Long = 0L,
    val pendingSplitOwedPaise: Long = 0L,
    val pendingSplitCount: Int = 0,
)

/** Outcome of attempting to save a transaction entry. */
sealed interface SaveEntryResult {
    data class Saved(val entry: ExpenseTransaction) : SaveEntryResult
    data class Error(val message: String) : SaveEntryResult
    data class ConfirmNegative(
        val account: AccountType,
        val resultingBalancePaise: Long,
    ) : SaveEntryResult
}

/**
 * Pure Kotlin state controller for Phase 3 (no Compose imports, fully JVM-testable).
 * UI observes [state] updates via Compose `mutableStateOf` wrapper in `AppShell`.
 */
class ExpenseController(
    private val repository: ExpenseRepository,
    private val preferences: UserPreferences,
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val todayProvider: () -> LocalDate = { LocalDate.now(zoneProvider()) },
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) {
    private var isSyncing: Boolean = false
    private var localChangeVersion: Long = 0L

    var state: ExpenseUiState = buildState(undoDeletedId = null, undoMessage = null)
        private set

    fun refresh() {
        state = buildState(
            undoDeletedId = state.undoDeletedId,
            undoMessage = state.undoMessage,
        )
    }

    /**
     * Saves opening UPI and Cash balances (blank counts as ₹0.00) and marks setup completed.
     * Returns an error message on invalid input, or `null` on success.
     */
    fun completeFirstSetup(upiRaw: String, cashRaw: String): String? {
        val upiPaise = parseOptionalOpening(upiRaw)
            ?: return "Enter a valid UPI balance (for example 1000 or 1000.50)."
        val cashPaise = parseOptionalOpening(cashRaw)
            ?: return "Enter a valid Cash balance (for example 500 or 500.50)."

        val now = nowMillisProvider()
        repository.addTransaction(
            type = TransactionType.OPENING,
            amountPaise = upiPaise,
            account = AccountType.UPI,
            dateTimeMillis = now,
        )
        repository.addTransaction(
            type = TransactionType.OPENING,
            amountPaise = cashPaise,
            account = AccountType.CASH,
            dateTimeMillis = now,
        )
        preferences.setSetupCompleted(true)
        markLocalChange()
        state = buildState(undoDeletedId = null, undoMessage = null)
        return null
    }

    fun getEntryById(id: String): ExpenseTransaction? = repository.getTransactionById(id)

    /**
     * Validates and saves a new or edited transaction.
     * Returns [SaveEntryResult.ConfirmNegative] if the entry would make the source account go below
     * zero and [allowNegative] is false; the user can still choose to save anyway.
     */
    fun saveEntry(
        editingId: String?,
        type: TransactionType,
        amountRaw: String,
        account: AccountType,
        toAccount: AccountType?,
        categoryId: String?,
        note: String,
        dateTimeMillis: Long,
        allowNegative: Boolean = false,
        receiptPhotoName: String? = null,
        locationName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        splitOwedRaw: String = "",
    ): SaveEntryResult {
        val amountPaise = MoneyRules.parseRupeesToPaise(amountRaw)
            ?: return SaveEntryResult.Error("Enter a valid amount (up to 2 decimal places).")

        if (type == TransactionType.OPENING) {
            if (amountPaise < 0L) return SaveEntryResult.Error("Opening balance cannot be negative.")
        } else if (amountPaise <= 0L) {
            return SaveEntryResult.Error("Amount must be more than ₹0.00.")
        }

        val resolvedSplitOwed = if (type == TransactionType.DEBIT && splitOwedRaw.trim().isNotEmpty()) {
            val parsedSplit = MoneyRules.parseRupeesToPaise(splitOwedRaw)
                ?: return SaveEntryResult.Error("Enter a valid owed split amount.")
            if (parsedSplit > amountPaise) {
                return SaveEntryResult.Error("Owed split amount cannot exceed entry total.")
            }
            parsedSplit
        } else {
            0L
        }

        val existing = editingId?.let { repository.getTransactionById(it) }
        val resolvedSplitSettled = if (resolvedSplitOwed == 0L) false else existing?.splitSettled ?: false

        val resolvedToAccount = if (type == TransactionType.TRANSFER) {
            toAccount ?: return SaveEntryResult.Error("Choose a destination account.")
        } else {
            null
        }
        if (type == TransactionType.TRANSFER && resolvedToAccount == account) {
            return SaveEntryResult.Error("Transfer accounts must be different.")
        }
        val resolvedCategoryId = if (type == TransactionType.DEBIT) {
            categoryId?.takeIf { it.isNotBlank() }
                ?: return SaveEntryResult.Error("Pick a category for this spend.")
        } else {
            null
        }
        val resolvedPhotoName = receiptPhotoName?.takeIf { it.isNotBlank() }
        val resolvedLocationName = locationName?.trim()?.takeIf { it.isNotEmpty() }

        val allActive = repository.listTransactions(includeDeleted = false)
        val candidateId = editingId ?: UUID.randomUUID().toString()
        val now = nowMillisProvider()
        val candidate = ExpenseTransaction(
            id = candidateId,
            type = type,
            amountPaise = amountPaise,
            account = account,
            toAccount = resolvedToAccount,
            categoryId = resolvedCategoryId,
            note = note.trim().takeIf { it.isNotEmpty() },
            dateTimeMillis = dateTimeMillis,
            createdAtMillis = now,
            updatedAtMillis = now,
            deleted = false,
            receiptPhotoName = resolvedPhotoName,
            locationName = resolvedLocationName,
            latitude = latitude,
            longitude = longitude,
            splitOwedPaise = resolvedSplitOwed,
            splitSettled = resolvedSplitSettled,
        )

        if (!allowNegative && (type == TransactionType.DEBIT || type == TransactionType.TRANSFER)) {
            if (MoneyRules.wouldMakeAccountNegative(allActive, candidate)) {
                val updatedList = allActive.filterNot { it.id == candidate.id } + candidate
                val nextBalance = MoneyRules.calculateAccountBalancePaise(updatedList, account)
                return SaveEntryResult.ConfirmNegative(
                    account = account,
                    resultingBalancePaise = nextBalance,
                )
            }
        }

        val saved = if (editingId == null) {
            repository.addTransaction(
                id = candidateId,
                type = type,
                amountPaise = amountPaise,
                account = account,
                toAccount = resolvedToAccount,
                categoryId = resolvedCategoryId,
                note = note,
                dateTimeMillis = dateTimeMillis,
                receiptPhotoName = resolvedPhotoName,
                locationName = resolvedLocationName,
                latitude = latitude,
                longitude = longitude,
                splitOwedPaise = resolvedSplitOwed,
                splitSettled = resolvedSplitSettled,
            )
        } else {
            repository.updateTransaction(
                id = editingId,
                type = type,
                amountPaise = amountPaise,
                account = account,
                toAccount = resolvedToAccount,
                categoryId = resolvedCategoryId,
                note = note,
                dateTimeMillis = dateTimeMillis,
                receiptPhotoName = resolvedPhotoName,
                locationName = resolvedLocationName,
                latitude = latitude,
                longitude = longitude,
                splitOwedPaise = resolvedSplitOwed,
                splitSettled = resolvedSplitSettled,
            )
        }

        if (type != TransactionType.OPENING) {
            preferences.setLastUsedAccount(account)
        }
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return SaveEntryResult.Saved(saved)
    }

    fun deleteEntry(id: String) {
        val deleted = repository.deleteTransaction(id) ?: return
        val label = deleted.note?.takeIf { it.isNotBlank() }
            ?: "Entry (${MoneyRules.formatInr(deleted.amountPaise)})"
        markLocalChange()
        state = buildState(
            undoDeletedId = deleted.id,
            undoMessage = "Deleted $label",
        )
    }

    fun undoLastDelete() {
        val id = state.undoDeletedId ?: return
        repository.restoreTransaction(id)
        markLocalChange()
        state = buildState(undoDeletedId = null, undoMessage = null)
    }

    /** Marks a split debit entry as settled and adds a matching reimbursement credit. */
    fun settleSplit(entryId: String, receiveAccount: AccountType): Boolean {
        repository.settleSplitTransaction(entryId, receiveAccount) ?: return false
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return true
    }

    /**
     * Records a debit or credit Cash entry so the app's Cash balance matches physical cash in wallet.
     */
    fun reconcileCashBalance(actualCashRaw: String): SaveEntryResult {
        val actualPaise = MoneyRules.parseRupeesToPaise(actualCashRaw)
            ?: return SaveEntryResult.Error("Enter a valid Cash amount.")
        val currentCash = state.balances.cashBalancePaise
        val adjustment = MoneyRules.computeCashWalletAdjustment(currentCash, actualPaise)
            ?: return SaveEntryResult.Error("Cash already matches ${MoneyRules.formatInr(currentCash)}.")

        val categoryId = if (adjustment.type == TransactionType.DEBIT) {
            state.categories.firstOrNull { it.id == "cat_other" }?.id
                ?: state.categories.firstOrNull()?.id
                ?: "cat_other"
        } else {
            null
        }
        val saved = repository.addTransaction(
            type = adjustment.type,
            amountPaise = adjustment.amountPaise,
            account = AccountType.CASH,
            categoryId = categoryId,
            note = "Cash wallet adjustment",
            dateTimeMillis = nowMillisProvider(),
        )
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return SaveEntryResult.Saved(saved)
    }

    fun continueAsGuest() {
        preferences.setAccountMode(AccountMode.GUEST)
        preferences.setSignedInEmail(null)
        preferences.setDriveAuthorized(false)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    /**
     * Transitions the account to Google mode without touching local SQLite entries,
     * so a Guest who logs in later keeps all existing entries.
     */
    fun completeGoogleLogin(email: String, driveAuthorized: Boolean) {
        preferences.setAccountMode(AccountMode.GOOGLE)
        preferences.setSignedInEmail(email)
        preferences.setDriveAuthorized(driveAuthorized)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun setSyncInProgress(syncing: Boolean) {
        isSyncing = syncing
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun onSyncSucceeded(
        syncedAtMillis: Long,
        changeVersionAtStart: Long,
        restoredAnyActiveTransactions: Boolean,
    ) {
        isSyncing = false
        preferences.setLastBackupAtMillis(syncedAtMillis)
        preferences.setLastBackupError(null)
        // Only clear the unsynced flag if no newer local edits happened while uploading.
        if (localChangeVersion == changeVersionAtStart) {
            preferences.setHasUnsyncedChanges(false)
        }
        if (restoredAnyActiveTransactions && !preferences.isSetupCompleted()) {
            preferences.setSetupCompleted(true)
        }
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun onSyncFailed(message: String) {
        isSyncing = false
        preferences.setLastBackupError(message)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun addCategory(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Enter a category name."
        if (state.categories.any { it.name.equals(trimmed, ignoreCase = true) }) {
            return "A category with this name already exists."
        }
        repository.addCategory(trimmed)
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return null
    }

    fun renameCategory(id: String, newName: String): String? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return "Enter a category name."
        if (state.categories.any { it.id != id && it.name.equals(trimmed, ignoreCase = true) }) {
            return "A category with this name already exists."
        }
        repository.renameCategory(id, trimmed)
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return null
    }

    fun deleteCategory(id: String) {
        repository.deleteCategory(id) ?: return
        markLocalChange()
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun setReminderEnabled(enabled: Boolean) {
        preferences.setReminderEnabled(enabled)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun setReminderTime(hour: Int, minute: Int) {
        preferences.setReminderTime(hour, minute)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        preferences.setAppLockEnabled(enabled)
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    fun toggleBalancesHidden() {
        preferences.setBalancesHidden(!preferences.isBalancesHidden())
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
    }

    /** Updates the optional monthly budget cap; blank turns it off. Returns error text if invalid. */
    fun setMonthlyBudget(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            preferences.setMonthlyBudgetPaise(null)
            state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
            return null
        }
        val paise = MoneyRules.parseRupeesToPaise(trimmed)
            ?: return "Enter a valid budget amount."
        if (paise <= 0L) {
            preferences.setMonthlyBudgetPaise(null)
        } else {
            preferences.setMonthlyBudgetPaise(paise)
        }
        state = buildState(undoDeletedId = state.undoDeletedId, undoMessage = state.undoMessage)
        return null
    }

    /**
     * Logs out of Google and clears local data on the phone so another account cannot inherit it.
     */
    fun logoutAndClearLocalData() {
        repository.clearAllAndReseedDefaults()
        preferences.setSetupCompleted(false)
        preferences.setLastUsedAccount(AccountType.UPI)
        preferences.setAccountMode(AccountMode.GUEST)
        preferences.setSignedInEmail(null)
        preferences.setDriveAuthorized(false)
        preferences.setLastBackupAtMillis(null)
        preferences.setHasUnsyncedChanges(false)
        preferences.setLastBackupError(null)
        preferences.setReminderEnabled(false)
        preferences.setAppLockEnabled(false)
        preferences.setBalancesHidden(false)
        preferences.setMonthlyBudgetPaise(null)
        isSyncing = false
        localChangeVersion = 0L
        state = buildState(undoDeletedId = null, undoMessage = null)
    }

    private fun markLocalChange() {
        localChangeVersion++
        if (preferences.getAccountMode() == AccountMode.GOOGLE) {
            preferences.setHasUnsyncedChanges(true)
        }
    }

    fun dismissUndo() {
        if (state.undoDeletedId != null) {
            state = state.copy(undoDeletedId = null, undoMessage = null)
        }
    }

    private fun parseOptionalOpening(raw: String): Long? {
        if (raw.trim().isEmpty()) return 0L
        return MoneyRules.parseRupeesToPaise(raw)
    }

    private fun buildState(undoDeletedId: String?, undoMessage: String?): ExpenseUiState {
        val transactions = repository.listTransactions(includeDeleted = false)
        val allCategories = repository.listCategories(includeDeleted = true)
        val activeCategories = allCategories.filter { !it.deleted }
        val balances = MoneyRules.calculateBalanceSummary(transactions)
        val today = todayProvider()
        val zone = zoneProvider()
        val todayRange = MoneyRules.dayRange(today, zone)
        val spentToday = MoneyRules.filterByRange(transactions, todayRange)
            .filter { it.type == TransactionType.DEBIT }
            .sumOf { it.personalSharePaise() }
        val monthRange = MoneyRules.monthRange(YearMonth.from(today), zone)
        val monthSpent = MoneyRules.filterByRange(transactions, monthRange)
            .filter { it.type == TransactionType.DEBIT }
            .sumOf { it.personalSharePaise() }
        val pendingSplits = transactions.filter { it.isPendingSplit() }
        val pendingSplitOwed = MoneyRules.calculatePendingSplitOwedPaise(pendingSplits)
        val authState = AuthState(
            mode = preferences.getAccountMode(),
            email = preferences.getSignedInEmail(),
            driveAuthorized = preferences.isDriveAuthorized(),
        )
        return ExpenseUiState(
            setupCompleted = preferences.isSetupCompleted(),
            authState = authState,
            lastUsedAccount = preferences.getLastUsedAccount(),
            balances = balances,
            spentTodayPaise = spentToday,
            transactions = transactions,
            recentTransactions = transactions.take(RECENT_LIMIT),
            categories = activeCategories,
            allCategories = allCategories,
            undoDeletedId = undoDeletedId,
            undoMessage = undoMessage,
            isSyncing = isSyncing,
            lastBackupAtMillis = preferences.getLastBackupAtMillis(),
            lastBackupError = preferences.getLastBackupError(),
            hasUnsyncedChanges = preferences.hasUnsyncedChanges(),
            localChangeVersion = localChangeVersion,
            reminderEnabled = preferences.isReminderEnabled(),
            reminderHour = preferences.getReminderHour(),
            reminderMinute = preferences.getReminderMinute(),
            appLockEnabled = preferences.isAppLockEnabled(),
            balancesHidden = preferences.isBalancesHidden(),
            monthlyBudgetPaise = preferences.getMonthlyBudgetPaise(),
            currentMonthSpentPaise = monthSpent,
            pendingSplitOwedPaise = pendingSplitOwed,
            pendingSplitCount = pendingSplits.size,
        )
    }

    private companion object {
        const val RECENT_LIMIT = 10
    }
}
