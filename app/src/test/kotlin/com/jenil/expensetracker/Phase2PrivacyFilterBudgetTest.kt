package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.data.ExpenseStorage
import com.jenil.expensetracker.data.UserPreferences
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BudgetLevel
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.ExpenseController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class Phase2PrivacyFilterBudgetTest {
    @Test
    fun `hasReceiptOnly filters strictly to entries with attached bill photo`() {
        val withBill = tx("1", note = "Medical store", photo = "bill_1.jpg")
        val withoutBill = tx("2", note = "Chai", photo = null)
        val blankBill = tx("3", note = "Parking", photo = "  ")

        val groups = ReportsLogic.filterAndGroupTransactions(
            transactions = listOf(withBill, withoutBill, blankBill),
            filter = HistoryFilter(hasReceiptOnly = true),
            zone = ZoneOffset.UTC,
        )
        assertEquals(1, groups.size)
        assertEquals(listOf("1"), groups.first().entries.map { it.id })
    }

    @Test
    fun `evaluateMonthlyBudget detects ok, near limit, and over budget states`() {
        val ok = ReportsLogic.evaluateMonthlyBudget(1_000_000L, 2_500_000L)
        assertEquals(BudgetLevel.OK, ok?.level)
        assertEquals(1_500_000L, ok?.remainingPaise)

        val near = ReportsLogic.evaluateMonthlyBudget(2_050_000L, 2_500_000L)
        assertEquals(BudgetLevel.NEAR_LIMIT, near?.level)

        val over = ReportsLogic.evaluateMonthlyBudget(2_750_000L, 2_500_000L)
        assertEquals(BudgetLevel.OVER_LIMIT, over?.level)
        assertEquals(-250_000L, over?.remainingPaise)
    }

    @Test
    fun `controller toggles balance privacy and updates monthly budget cleanly`() {
        val today = LocalDate.of(2026, 12, 26)
        val noon = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val repo = ExpenseRepository(InMemoryPhase2Storage(), clockMillis = { noon })
        repo.ensureDefaultCategories()
        val prefs = InMemoryPhase2Prefs().apply { setSetupCompleted(true) }
        val controller = ExpenseController(
            repository = repo,
            preferences = prefs,
            zoneProvider = { ZoneOffset.UTC },
            todayProvider = { today },
            nowMillisProvider = { noon },
        )

        assertFalse(controller.state.balancesHidden)
        controller.toggleBalancesHidden()
        assertTrue(controller.state.balancesHidden)
        controller.toggleBalancesHidden()
        assertFalse(controller.state.balancesHidden)

        assertNull(controller.setMonthlyBudget("25000"))
        assertEquals(2_500_000L, controller.state.monthlyBudgetPaise)

        assertNotNull(controller.setMonthlyBudget("abc"))
        assertEquals(2_500_000L, controller.state.monthlyBudgetPaise)

        assertNull(controller.setMonthlyBudget(""))
        assertNull(controller.state.monthlyBudgetPaise)
    }

    private fun tx(id: String, note: String, photo: String?) = ExpenseTransaction(
        id = id,
        type = TransactionType.DEBIT,
        amountPaise = 15_000L,
        account = AccountType.UPI,
        categoryId = "cat_other",
        note = note,
        dateTimeMillis = 1_798_286_400_000L,
        createdAtMillis = 1_798_286_400_000L,
        updatedAtMillis = 1_798_286_400_000L,
        receiptPhotoName = photo,
    )
}

private class InMemoryPhase2Storage : ExpenseStorage {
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

private class InMemoryPhase2Prefs : UserPreferences {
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
