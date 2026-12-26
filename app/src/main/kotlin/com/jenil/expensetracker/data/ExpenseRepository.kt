package com.jenil.expensetracker.data

import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BalanceSummary
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.EntryValidator
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.RecurringBill
import com.jenil.expensetracker.domain.RecurringBillRules
import com.jenil.expensetracker.domain.TransactionType
import java.util.UUID

/**
 * Storage contract for transactions, categories, and fixed recurring bills so repositories
 * and domain logic can be unit-tested on the JVM without requiring Android framework stubs.
 */
interface ExpenseStorage {
    fun upsertTransaction(entry: ExpenseTransaction)
    fun findTransactionById(id: String): ExpenseTransaction?
    fun getAllTransactions(includeDeleted: Boolean): List<ExpenseTransaction>
    fun insertCategoryIfAbsent(category: Category)
    fun upsertCategory(category: Category)
    fun findCategoryById(id: String): Category?
    fun getAllCategories(includeDeleted: Boolean): List<Category>
    fun upsertRecurringBill(bill: RecurringBill) {}
    fun findRecurringBillById(id: String): RecurringBill? = null
    fun getAllRecurringBills(includeDeleted: Boolean): List<RecurringBill> = emptyList()
    fun replaceAllData(
        categories: List<Category>,
        transactions: List<ExpenseTransaction>,
        recurringBills: List<RecurringBill> = emptyList(),
    )
}

/**
 * Repository implementing CRUD, soft deletes, Undo restore, default category seeding,
 * and balance calculation using Section 5 and Section 6 rules.
 */
class ExpenseRepository(
    private val storage: ExpenseStorage,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    fun ensureDefaultCategories() {
        val now = clockMillis()
        for (category in DefaultCategories.seed(now)) {
            storage.insertCategoryIfAbsent(category)
        }
    }

    fun listCategories(includeDeleted: Boolean = false): List<Category> =
        storage.getAllCategories(includeDeleted)

    fun addCategory(name: String, id: String = idGenerator()): Category {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Category name cannot be empty." }
        val category = Category(
            id = id,
            name = trimmed,
            updatedAtMillis = clockMillis(),
            deleted = false,
        )
        storage.upsertCategory(category)
        return category
    }

    fun renameCategory(id: String, newName: String): Category {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "Category name cannot be empty." }
        val existing = storage.findCategoryById(id)
            ?: throw NoSuchElementException("Category not found: $id")
        val updated = existing.copy(
            name = trimmed,
            updatedAtMillis = clockMillis(),
        )
        storage.upsertCategory(updated)
        return updated
    }

    /** Soft-deletes a category so old entries retain their original category name. */
    fun deleteCategory(id: String): Category? {
        val existing = storage.findCategoryById(id) ?: return null
        if (existing.deleted) return existing
        val tombstone = existing.copy(deleted = true, updatedAtMillis = clockMillis())
        storage.upsertCategory(tombstone)
        return tombstone
    }

    fun listTransactions(includeDeleted: Boolean = false): List<ExpenseTransaction> =
        storage.getAllTransactions(includeDeleted)

    fun getTransactionById(id: String): ExpenseTransaction? =
        storage.findTransactionById(id)

    fun addTransaction(
        type: TransactionType,
        amountPaise: Long,
        account: AccountType,
        dateTimeMillis: Long,
        toAccount: AccountType? = null,
        categoryId: String? = null,
        note: String? = null,
        id: String = idGenerator(),
        receiptPhotoName: String? = null,
        locationName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ): ExpenseTransaction {
        val now = clockMillis()
        val entry = ExpenseTransaction(
            id = id,
            type = type,
            amountPaise = amountPaise,
            account = account,
            toAccount = toAccount,
            categoryId = categoryId,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            dateTimeMillis = dateTimeMillis,
            createdAtMillis = now,
            updatedAtMillis = now,
            deleted = false,
            receiptPhotoName = receiptPhotoName?.takeIf { it.isNotBlank() },
            locationName = locationName?.trim()?.takeIf { it.isNotEmpty() },
            latitude = latitude,
            longitude = longitude,
        )
        EntryValidator.requireValid(entry)
        storage.upsertTransaction(entry)
        return entry
    }

    fun updateTransaction(
        id: String,
        type: TransactionType,
        amountPaise: Long,
        account: AccountType,
        dateTimeMillis: Long,
        toAccount: AccountType? = null,
        categoryId: String? = null,
        note: String? = null,
        receiptPhotoName: String? = null,
        locationName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ): ExpenseTransaction {
        val existing = storage.findTransactionById(id)
            ?: throw NoSuchElementException("Transaction not found: $id")
        val updated = existing.copy(
            type = type,
            amountPaise = amountPaise,
            account = account,
            toAccount = toAccount,
            categoryId = categoryId,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            dateTimeMillis = dateTimeMillis,
            updatedAtMillis = clockMillis(),
            receiptPhotoName = receiptPhotoName?.takeIf { it.isNotBlank() },
            locationName = locationName?.trim()?.takeIf { it.isNotEmpty() },
            latitude = latitude,
            longitude = longitude,
        )
        EntryValidator.requireValid(updated)
        storage.upsertTransaction(updated)
        return updated
    }

    /** Soft-deletes the entry so Drive sync never resurrects deleted rows. */
    fun deleteTransaction(id: String): ExpenseTransaction? {
        val existing = storage.findTransactionById(id) ?: return null
        if (existing.deleted) return existing
        val tombstone = existing.copy(deleted = true, updatedAtMillis = clockMillis())
        storage.upsertTransaction(tombstone)
        return tombstone
    }

    /** Restores a soft-deleted entry (used by Undo after delete in Phase 3). */
    fun restoreTransaction(id: String): ExpenseTransaction? {
        val existing = storage.findTransactionById(id) ?: return null
        if (!existing.deleted) return existing
        val restored = existing.copy(deleted = false, updatedAtMillis = clockMillis())
        storage.upsertTransaction(restored)
        return restored
    }

    fun calculateBalances(): BalanceSummary =
        MoneyRules.calculateBalanceSummary(listTransactions(includeDeleted = false))

    fun calculateAccountBalancePaise(account: AccountType): Long =
        MoneyRules.calculateAccountBalancePaise(listTransactions(includeDeleted = false), account)

    fun listRecurringBills(includeDeleted: Boolean = false): List<RecurringBill> =
        storage.getAllRecurringBills(includeDeleted)

    fun getRecurringBillById(id: String): RecurringBill? =
        storage.findRecurringBillById(id)

    fun addRecurringBill(
        name: String,
        amountPaise: Long,
        account: AccountType,
        categoryId: String,
        repeatMonths: Int,
        nextDueEpochDay: Long,
        note: String? = null,
        id: String = idGenerator(),
    ): RecurringBill {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Bill name cannot be empty." }
        require(amountPaise >= 0L) { "Bill amount cannot be negative." }
        require(repeatMonths >= 1) { "Repeat interval must be at least 1 month." }
        val bill = RecurringBill(
            id = id,
            name = trimmed,
            amountPaise = amountPaise,
            account = account,
            categoryId = categoryId,
            repeatMonths = repeatMonths,
            nextDueEpochDay = nextDueEpochDay,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            updatedAtMillis = clockMillis(),
            deleted = false,
        )
        storage.upsertRecurringBill(bill)
        return bill
    }

    fun updateRecurringBill(
        id: String,
        name: String,
        amountPaise: Long,
        account: AccountType,
        categoryId: String,
        repeatMonths: Int,
        nextDueEpochDay: Long,
        note: String? = null,
    ): RecurringBill {
        val existing = storage.findRecurringBillById(id)
            ?: throw NoSuchElementException("Recurring bill not found: $id")
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Bill name cannot be empty." }
        require(amountPaise >= 0L) { "Bill amount cannot be negative." }
        require(repeatMonths >= 1) { "Repeat interval must be at least 1 month." }
        val updated = existing.copy(
            name = trimmed,
            amountPaise = amountPaise,
            account = account,
            categoryId = categoryId,
            repeatMonths = repeatMonths,
            nextDueEpochDay = nextDueEpochDay,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            updatedAtMillis = clockMillis(),
        )
        storage.upsertRecurringBill(updated)
        return updated
    }

    fun deleteRecurringBill(id: String): RecurringBill? {
        val existing = storage.findRecurringBillById(id) ?: return null
        if (existing.deleted) return existing
        val tombstone = existing.copy(deleted = true, updatedAtMillis = clockMillis())
        storage.upsertRecurringBill(tombstone)
        return tombstone
    }

    /**
     * Records a real DEBIT entry for the bill using [actualAmountPaise] (supporting variable bills
     * like electricity that change every cycle) and advances its next due date by `repeatMonths`.
     */
    fun markRecurringBillPaid(
        id: String,
        paidAtMillis: Long = clockMillis(),
        actualAmountPaise: Long? = null,
        accountOverride: AccountType? = null,
        updateUsualAmount: Boolean = false,
    ): Pair<ExpenseTransaction, RecurringBill> {
        val bill = storage.findRecurringBillById(id)
            ?: throw NoSuchElementException("Recurring bill not found: $id")
        val resolvedAmount = actualAmountPaise ?: bill.amountPaise
        require(resolvedAmount > 0L) { "Enter the actual amount paid (more than ₹0.00)." }
        val resolvedAccount = accountOverride ?: bill.account
        val tx = addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = resolvedAmount,
            account = resolvedAccount,
            dateTimeMillis = paidAtMillis,
            categoryId = bill.categoryId,
            note = bill.note ?: bill.name,
        )
        val advanced = bill.copy(
            amountPaise = if (updateUsualAmount) resolvedAmount else bill.amountPaise,
            account = if (updateUsualAmount) resolvedAccount else bill.account,
            nextDueEpochDay = RecurringBillRules.nextDueAfterPaying(bill.nextDueEpochDay, bill.repeatMonths),
            updatedAtMillis = clockMillis(),
        )
        storage.upsertRecurringBill(advanced)
        return tx to advanced
    }

    fun replaceAllData(
        categories: List<Category>,
        transactions: List<ExpenseTransaction>,
        recurringBills: List<RecurringBill> = emptyList(),
    ) {
        storage.replaceAllData(categories, transactions, recurringBills)
    }

    fun clearAllAndReseedDefaults() {
        storage.replaceAllData(
            categories = DefaultCategories.seed(clockMillis()),
            transactions = emptyList(),
            recurringBills = emptyList(),
        )
    }
}
