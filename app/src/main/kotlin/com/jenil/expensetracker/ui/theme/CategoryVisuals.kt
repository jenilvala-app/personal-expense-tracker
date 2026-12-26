package com.jenil.expensetracker.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import dev.irisui.core.IrisIcons

/** Semantic icon and color mappings for transactions while keeping chrome neutral monochrome. */
object TransactionVisuals {
    fun iconFor(entry: ExpenseTransaction): ImageVector = when (entry.type) {
        TransactionType.DEBIT -> ExpenseIcons.Rupee
        TransactionType.CREDIT -> IrisIcons.ArrowUp
        TransactionType.TRANSFER -> ExpenseIcons.Transfer
        TransactionType.OPENING -> if (entry.account == AccountType.UPI) ExpenseIcons.Wallet else ExpenseIcons.Cash
    }

    fun tintFor(entry: ExpenseTransaction): Color = when (entry.type) {
        TransactionType.DEBIT -> ExpenseSemanticColors.Spend
        TransactionType.CREDIT -> ExpenseSemanticColors.Income
        TransactionType.TRANSFER -> ExpenseSemanticColors.Transfer
        TransactionType.OPENING -> if (entry.account == AccountType.UPI) ExpenseSemanticColors.Upi else ExpenseSemanticColors.Cash
    }

    fun displayAmount(entry: ExpenseTransaction): String {
        val formatted = MoneyRules.formatInr(entry.amountPaise)
        return when (entry.type) {
            TransactionType.DEBIT -> "-$formatted"
            TransactionType.CREDIT -> "+$formatted"
            TransactionType.TRANSFER -> formatted
            TransactionType.OPENING -> formatted
        }
    }

    fun displayTitle(entry: ExpenseTransaction, categoryNames: Map<String, String>): String {
        if (!entry.note.isNullOrBlank()) return entry.note
        return when (entry.type) {
            TransactionType.DEBIT -> categoryNames[entry.categoryId] ?: "Spend"
            TransactionType.CREDIT -> "Money in"
            TransactionType.TRANSFER -> {
                val from = accountLabel(entry.account)
                val to = entry.toAccount?.let(::accountLabel) ?: ""
                "Transfer: $from → $to"
            }
            TransactionType.OPENING -> "Opening balance (${accountLabel(entry.account)})"
        }
    }

    fun displayAccountLabel(entry: ExpenseTransaction): String = when (entry.type) {
        TransactionType.TRANSFER -> {
            val from = accountLabel(entry.account)
            val to = entry.toAccount?.let(::accountLabel) ?: ""
            "$from → $to"
        }
        else -> accountLabel(entry.account)
    }

    fun accountLabel(account: AccountType): String = when (account) {
        AccountType.UPI -> "UPI"
        AccountType.CASH -> "Cash"
    }

    /** Vivid ColorOS semantic color mapped deterministically to a category ID for split views & bills. */
    fun categoryColor(categoryId: String): Color = when (categoryId) {
        "cat_tea_snacks" -> Color(0xFFF97316)
        "cat_food" -> Color(0xFFEB3B2F)
        "cat_travel" -> Color(0xFF3B82F6)
        "cat_petrol" -> Color(0xFFA16207)
        "cat_grocery" -> Color(0xFF10B981)
        "cat_recharge_bills" -> Color(0xFF7C3AED)
        "cat_study" -> Color(0xFF0EA5E9)
        "cat_shopping" -> Color(0xFFEC4899)
        "cat_health" -> Color(0xFF24B232)
        "cat_fun" -> Color(0xFFF08222)
        "cat_other" -> Color(0xFF0D9488)
        else -> {
            val palette = listOf(
                Color(0xFF3B82F6),
                Color(0xFF10B981),
                Color(0xFF7C3AED),
                Color(0xFFF97316),
                Color(0xFF0EA5E9),
                Color(0xFF0D9488),
                Color(0xFFEB3B2F),
                Color(0xFFA16207),
            )
            val idx = (categoryId.hashCode() and 0x7FFFFFFF) % palette.size
            palette[idx]
        }
    }
}
