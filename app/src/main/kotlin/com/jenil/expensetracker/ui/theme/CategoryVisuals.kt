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
}
