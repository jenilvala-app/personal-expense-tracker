package com.jenil.expensetracker.domain

/** Where money is stored. */
enum class AccountType(val dbValue: String) {
    UPI("upi"),
    CASH("cash");

    companion object {
        fun fromDbValue(value: String): AccountType =
            entries.firstOrNull { it.dbValue == value }
                ?: throw IllegalArgumentException("Unknown account type: $value")
    }
}

/** Type of transaction entry. */
enum class TransactionType(val dbValue: String) {
    CREDIT("credit"),
    DEBIT("debit"),
    TRANSFER("transfer"),
    OPENING("opening");

    companion object {
        fun fromDbValue(value: String): TransactionType =
            entries.firstOrNull { it.dbValue == value }
                ?: throw IllegalArgumentException("Unknown transaction type: $value")
    }
}

/**
 * Single ledger entry.
 * All money is stored as an integer number of paise (₹10.50 = 1050L).
 */
data class ExpenseTransaction(
    val id: String,
    val type: TransactionType,
    val amountPaise: Long,
    val account: AccountType,
    val toAccount: AccountType? = null,
    val categoryId: String? = null,
    val note: String? = null,
    val dateTimeMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val deleted: Boolean = false,
    val receiptPhotoName: String? = null,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val splitOwedPaise: Long = 0L,
    val splitSettled: Boolean = false,
) {
    /** Net personal expense share after subtracting any friend-owed split portion on debits. */
    fun personalSharePaise(): Long =
        if (type == TransactionType.DEBIT) (amountPaise - splitOwedPaise).coerceAtLeast(0L) else amountPaise

    fun isPendingSplit(): Boolean =
        !deleted && type == TransactionType.DEBIT && splitOwedPaise > 0L && !splitSettled
}

/** Spending category with soft-delete support for future Drive sync. */
data class Category(
    val id: String,
    val name: String,
    val updatedAtMillis: Long,
    val deleted: Boolean = false,
)

/**
 * Default categories with fixed IDs so multiple phones never create duplicates during sync.
 */
object DefaultCategories {
    val entries: List<Pair<String, String>> = listOf(
        "cat_tea_snacks" to "Tea and Snacks",
        "cat_food" to "Food",
        "cat_travel" to "Travel",
        "cat_petrol" to "Petrol",
        "cat_grocery" to "Grocery",
        "cat_recharge_bills" to "Recharge and Bills",
        "cat_study" to "Study",
        "cat_shopping" to "Shopping",
        "cat_health" to "Health",
        "cat_fun" to "Fun",
        "cat_other" to "Other",
    )

    fun seed(timestampMillis: Long): List<Category> = entries.map { (id, name) ->
        Category(
            id = id,
            name = name,
            updatedAtMillis = timestampMillis,
            deleted = false,
        )
    }
}

/** Calculated snapshot derived strictly from ledger entries (never persisted). */
data class BalanceSummary(
    val upiBalancePaise: Long,
    val cashBalancePaise: Long,
    val totalBalancePaise: Long,
    val totalSpentPaise: Long,
    val totalIncomePaise: Long,
)

/** Validates a transaction against Section 5 data model rules. */
object EntryValidator {
    fun validate(entry: ExpenseTransaction): List<String> {
        val errors = mutableListOf<String>()
        if (entry.id.isBlank()) {
            errors += "Transaction ID must not be blank."
        }
        when (entry.type) {
            TransactionType.OPENING -> {
                if (entry.amountPaise < 0L) {
                    errors += "Opening balance cannot be negative."
                }
            }
            TransactionType.CREDIT, TransactionType.DEBIT, TransactionType.TRANSFER -> {
                if (entry.amountPaise <= 0L) {
                    errors += "Amount must be greater than zero."
                }
            }
        }
        when (entry.type) {
            TransactionType.TRANSFER -> {
                if (entry.toAccount == null) {
                    errors += "Transfer requires a destination account."
                } else if (entry.toAccount == entry.account) {
                    errors += "Transfer source and destination accounts must differ."
                }
            }
            else -> {
                if (entry.toAccount != null) {
                    errors += "Only transfer entries may specify a destination account."
                }
            }
        }
        if (entry.type == TransactionType.DEBIT && entry.categoryId.isNullOrBlank()) {
            errors += "Spend entries require a category."
        }
        if (entry.splitOwedPaise < 0L) {
            errors += "Split owed amount cannot be negative."
        }
        if (entry.type != TransactionType.DEBIT && (entry.splitOwedPaise > 0L || entry.splitSettled)) {
            errors += "Only spend entries can have split amounts."
        }
        if (entry.splitOwedPaise > entry.amountPaise) {
            errors += "Split owed amount cannot exceed entry total."
        }
        return errors
    }

    fun requireValid(entry: ExpenseTransaction) {
        val errors = validate(entry)
        require(errors.isEmpty()) { errors.joinToString(" ") }
    }
}
