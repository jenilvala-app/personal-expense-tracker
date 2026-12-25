package com.jenil.expensetracker

import com.jenil.expensetracker.data.ExpenseRepository
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.DefaultCategories
import com.jenil.expensetracker.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryTest {

    @Test
    fun seedingDefaultCategoriesTwiceCreatesNoDuplicatesAndUsesFixedIds() {
        var tick = 100L
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { tick++ })
        repo.ensureDefaultCategories()
        repo.ensureDefaultCategories()

        val categories = repo.listCategories()
        assertEquals(11, categories.size)
        assertEquals(
            DefaultCategories.entries.map { it.first },
            categories.map { it.id },
        )
        assertEquals(
            listOf(
                "Tea and Snacks",
                "Food",
                "Travel",
                "Petrol",
                "Grocery",
                "Recharge and Bills",
                "Study",
                "Shopping",
                "Health",
                "Fun",
                "Other",
            ),
            categories.map { it.name },
        )
    }

    @Test
    fun crudUpdatesTimestampAndPreservesCreatedAt() {
        var clock = 1_000L
        val repo = ExpenseRepository(InMemoryExpenseStorage(), clockMillis = { clock })

        val added = repo.addTransaction(
            type = TransactionType.DEBIT,
            amountPaise = 2_500L,
            account = AccountType.CASH,
            dateTimeMillis = 500L,
            categoryId = "cat_tea_snacks",
            note = "  chai  ",
        )
        assertEquals("chai", added.note)
        assertEquals(1_000L, added.createdAtMillis)
        assertEquals(1_000L, added.updatedAtMillis)

        clock = 2_000L
        val updated = repo.updateTransaction(
            id = added.id,
            type = TransactionType.DEBIT,
            amountPaise = 3_000L,
            account = AccountType.UPI,
            dateTimeMillis = 600L,
            categoryId = "cat_food",
            note = "   ",
        )
        assertEquals(1_000L, updated.createdAtMillis)
        assertEquals(2_000L, updated.updatedAtMillis)
        assertNull(updated.note)
        assertEquals(3_000L, updated.amountPaise)
        assertEquals(AccountType.UPI, updated.account)

        clock = 3_000L
        val deleted = repo.deleteTransaction(added.id)
        assertNotNull(deleted)
        assertTrue(deleted!!.deleted)
        assertEquals(3_000L, deleted.updatedAtMillis)
        assertTrue(repo.listTransactions().isEmpty())
    }

    @Test
    fun openingZeroIsAllowedButZeroDebitIsRejected() {
        val repo = ExpenseRepository(InMemoryExpenseStorage())
        val opening = repo.addTransaction(TransactionType.OPENING, 0L, AccountType.CASH, 100L)
        assertEquals(0L, opening.amountPaise)

        expectInvalid {
            repo.addTransaction(TransactionType.DEBIT, 0L, AccountType.CASH, 100L, categoryId = "cat_other")
        }
    }

    @Test
    fun validationRejectsMissingCategoryAndInvalidTransfer() {
        val repo = ExpenseRepository(InMemoryExpenseStorage())

        expectInvalid {
            repo.addTransaction(TransactionType.DEBIT, 500L, AccountType.UPI, 100L, categoryId = null)
        }
        expectInvalid {
            repo.addTransaction(TransactionType.TRANSFER, 500L, AccountType.UPI, 100L, toAccount = null)
        }
        expectInvalid {
            repo.addTransaction(TransactionType.TRANSFER, 500L, AccountType.UPI, 100L, toAccount = AccountType.UPI)
        }
        expectInvalid {
            repo.addTransaction(TransactionType.CREDIT, 500L, AccountType.UPI, 100L, toAccount = AccountType.CASH)
        }
    }

    private fun expectInvalid(block: () -> Unit) {
        var failed = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue("Expected IllegalArgumentException", failed)
    }
}
