package com.jenil.expensetracker.data

import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.BalanceSummary
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.EntryValidator
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import java.util.UUID

/**
 * Storage contract for transactions and categories so repositories and domain logic
 * can be unit-tested on the JVM without requiring Android framework stubs.
 */
interface ExpenseStorage {
    fun upsertTransaction(entry: ExpenseTransaction)
    fun findTransactionById(id: String): ExpenseTransaction?
    fun getAllTransactions(includeDeleted: Boolean): List<ExpenseTransaction>
    fun insertCategoryIfAbsent(category: Category)
    fun upsertCategory(category: Category)
    fun findCategoryById(id: String): Category?
    fun getAllCategories(includeDeleted: Boolean): List<Category>
    fun replaceAllData(categories: List<Category>, transactions: List<ExpenseTransaction>)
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
        splitOwedPaise: Long = 0L,
        splitSettled: Boolean = false,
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
            splitOwedPaise = splitOwedPaise,
            splitSettled = splitSettled,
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
        splitOwedPaise: Long = 0L,
        splitSettled: Boolean = false,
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
            splitOwedPaise = splitOwedPaise,
            splitSettled = splitSettled,
        )
        EntryValidator.requireValid(updated)
        storage.upsertTransaction(updated)
        return updated
    }

    /**
     * Marks a pending split debit as settled and adds a matching reimbursement credit into
     * [receiveAccount] so the real UPI/Cash balance reflects the money coming back.
     */
    fun settleSplitTransaction(
        debitId: String,
        receiveAccount: AccountType,
    ): Pair<ExpenseTransaction, ExpenseTransaction>? {
        val existing = storage.findTransactionById(debitId) ?: return null
        if (!existing.isPendingSplit()) return null
        val now = clockMillis()
        val updatedDebit = existing.copy(
            splitSettled = true,
            updatedAtMillis = now,
        )
        EntryValidator.requireValid(updatedDebit)
        storage.upsertTransaction(updatedDebit)

        val settlementNote = existing.note?.takeIf { it.isNotBlank() }?.let { "Settled: $it" } ?: "Split settled"
        val settlementCredit = ExpenseTransaction(
            id = idGenerator(),
            type = TransactionType.CREDIT,
            amountPaise = existing.splitOwedPaise,
            account = receiveAccount,
            note = settlementNote,
            dateTimeMillis = now,
            createdAtMillis = now,
            updatedAtMillis = now,
            deleted = false,
        )
        EntryValidator.requireValid(settlementCredit)
        storage.upsertTransaction(settlementCredit)
        return updatedDebit to settlementCredit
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

    fun replaceAllData(categories: List<Category>, transactions: List<ExpenseTransaction>) {
        storage.replaceAllData(categories, transactions)
    }

    fun clearAllAndReseedDefaults() {
        storage.replaceAllData(
            categories = DefaultCategories.seed(clockMillis()),
            transactions = emptyList(),
        )
    }
}
