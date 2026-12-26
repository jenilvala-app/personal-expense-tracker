package com.jenil.expensetracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Inclusive timestamp bounds `[startInclusiveMillis, endInclusiveMillis]`. */
data class DateRangeBounds(
    val startInclusiveMillis: Long,
    val endInclusiveMillis: Long,
) {
    init {
        require(endInclusiveMillis >= startInclusiveMillis) {
            "End time must not be before start time."
        }
    }

    fun contains(epochMillis: Long): Boolean =
        epochMillis in startInclusiveMillis..endInclusiveMillis
}

/**
 * Pure integer money calculations and Indian date/currency rules from Section 6.
 * Never uses floating-point (`Double`/`Float`) for money.
 */
object MoneyRules {
    /**
     * Account balance = opening + credit + transfer in - debit - transfer out.
     * Deleted entries are ignored.
     */
    fun calculateAccountBalancePaise(
        transactions: Iterable<ExpenseTransaction>,
        account: AccountType,
    ): Long {
        var balance = 0L
        for (entry in transactions) {
            if (entry.deleted) continue
            when (entry.type) {
                TransactionType.OPENING, TransactionType.CREDIT -> {
                    if (entry.account == account) balance += entry.amountPaise
                }
                TransactionType.DEBIT -> {
                    if (entry.account == account) balance -= entry.amountPaise
                }
                TransactionType.TRANSFER -> {
                    if (entry.account == account) balance -= entry.amountPaise
                    if (entry.toAccount == account) balance += entry.amountPaise
                }
            }
        }
        return balance
    }

    /**
     * Computes UPI, Cash, total balance, total spent (debit only), and total income (credit only).
     * Transfers and opening balances are excluded from total spent and total income.
     */
    fun calculateBalanceSummary(transactions: Iterable<ExpenseTransaction>): BalanceSummary {
        var upi = 0L
        var cash = 0L
        var spent = 0L
        var income = 0L
        for (entry in transactions) {
            if (entry.deleted) continue
            when (entry.type) {
                TransactionType.OPENING -> {
                    if (entry.account == AccountType.UPI) upi += entry.amountPaise else cash += entry.amountPaise
                }
                TransactionType.CREDIT -> {
                    if (entry.account == AccountType.UPI) upi += entry.amountPaise else cash += entry.amountPaise
                    income += entry.amountPaise
                }
                TransactionType.DEBIT -> {
                    if (entry.account == AccountType.UPI) upi -= entry.amountPaise else cash -= entry.amountPaise
                    spent += entry.amountPaise
                }
                TransactionType.TRANSFER -> {
                    if (entry.account == AccountType.UPI) upi -= entry.amountPaise else cash -= entry.amountPaise
                    when (entry.toAccount) {
                        AccountType.UPI -> upi += entry.amountPaise
                        AccountType.CASH -> cash += entry.amountPaise
                        null -> Unit
                    }
                }
            }
        }
        return BalanceSummary(
            upiBalancePaise = upi,
            cashBalancePaise = cash,
            totalBalancePaise = upi + cash,
            totalSpentPaise = spent,
            totalIncomePaise = income,
        )
    }

    /**
     * Returns true if saving [candidate] (adding a new entry or replacing an existing entry with
     * the same ID) would cause the affected source account balance to drop below zero.
     */
    fun wouldMakeAccountNegative(
        existingTransactions: List<ExpenseTransaction>,
        candidate: ExpenseTransaction,
    ): Boolean {
        val updated = existingTransactions.filterNot { it.id == candidate.id } + candidate
        return calculateAccountBalancePaise(updated, candidate.account) < 0L
    }

    /**
     * Formats integer paise in Indian numbering style, e.g. `₹1,23,456.00` or `-₹50.00`.
     */
    fun formatInr(paise: Long): String {
        val negative = paise < 0L
        if (paise == Long.MIN_VALUE) {
            return "-₹${formatIndianGrouping("92233720368547758")}.08"
        }
        val absPaise = kotlin.math.abs(paise)
        val rupees = absPaise / 100L
        val remPaise = absPaise % 100L
        val formattedRupees = formatIndianGrouping(rupees.toString())
        val paisePart = remPaise.toString().padStart(2, '0')
        return if (negative) "-₹$formattedRupees.$paisePart" else "₹$formattedRupees.$paisePart"
    }

    /**
     * Parses a user-entered rupee string (e.g. "10.50", "1,234", "₹500.5") strictly using
     * integer arithmetic. Returns null for empty, negative, malformed, or overflowing input.
     */
    fun parseRupeesToPaise(raw: String): Long? {
        val cleaned = raw.trim().replace("₹", "").replace(",", "").replace(" ", "")
        if (cleaned.isEmpty() || cleaned.startsWith("-") || cleaned.startsWith("+")) return null
        val parts = cleaned.split('.')
        if (parts.size > 2) return null

        val wholeStr = parts[0].ifEmpty { "0" }
        val fracStr = parts.getOrNull(1) ?: ""
        if (!wholeStr.all { it.isDigit() } || !fracStr.all { it.isDigit() }) return null
        if (fracStr.length > 2) return null
        if (parts[0].isEmpty() && fracStr.isEmpty()) return null

        val whole = wholeStr.toLongOrNull() ?: return null
        val frac = fracStr.padEnd(2, '0').toLong()
        return try {
            val wholePaise = Math.multiplyExact(whole, 100L)
            Math.addExact(wholePaise, frac)
        } catch (_: ArithmeticException) {
            null
        }
    }

    /** Day: 12:00:00.000 AM to 11:59:59.999 PM in [zone]. */
    fun dayRange(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): DateRangeBounds {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        return DateRangeBounds(start, end)
    }

    /** Week: Monday 12:00 AM to Sunday 11:59:59.999 PM in [zone]. */
    fun weekRange(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): DateRangeBounds {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return customRange(monday, sunday, zone)
    }

    /** Month: 1st to last day of [yearMonth] in [zone]. */
    fun monthRange(yearMonth: YearMonth, zone: ZoneId = ZoneId.systemDefault()): DateRangeBounds =
        customRange(yearMonth.atDay(1), yearMonth.atEndOfMonth(), zone)

    /** Year: January 1 to December 31 of [year] in [zone]. */
    fun yearRange(year: Int, zone: ZoneId = ZoneId.systemDefault()): DateRangeBounds =
        customRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), zone)

    /** Custom range: both [startDate] and [endDate] are inclusive in [zone]. */
    fun customRange(
        startDate: LocalDate,
        endDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): DateRangeBounds {
        require(!endDate.isBefore(startDate)) { "End date cannot be before start date." }
        val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        return DateRangeBounds(start, end)
    }

    /** Filters non-deleted entries whose `dateTimeMillis` falls inside [range]. */
    fun filterByRange(
        transactions: Iterable<ExpenseTransaction>,
        range: DateRangeBounds,
    ): List<ExpenseTransaction> = transactions.filter { !it.deleted && range.contains(it.dateTimeMillis) }

    /** Sums un-settled split amounts owed back to the user across all active debit entries. */
    fun calculatePendingSplitOwedPaise(transactions: Iterable<ExpenseTransaction>): Long =
        transactions.filter { it.isPendingSplit() }.sumOf { it.splitOwedPaise }

    /** Describes the ledger adjustment needed so Cash matches an actual physical wallet count. */
    data class WalletAdjustment(
        val type: TransactionType,
        val amountPaise: Long,
    )

    /**
     * Returns a DEBIT (if actual < recorded) or CREDIT (if actual > recorded) needed to reconcile
     * physical wallet cash against [currentBalancePaise], or `null` when already equal.
     */
    fun computeCashWalletAdjustment(
        currentBalancePaise: Long,
        actualBalancePaise: Long,
    ): WalletAdjustment? {
        if (actualBalancePaise < 0L) return null
        val diff = actualBalancePaise - currentBalancePaise
        return when {
            diff == 0L -> null
            diff > 0L -> WalletAdjustment(TransactionType.CREDIT, diff)
            else -> WalletAdjustment(TransactionType.DEBIT, -diff)
        }
    }

    private fun formatIndianGrouping(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val groups = mutableListOf<String>()
        var end = remaining.length
        while (end > 0) {
            val start = (end - 2).coerceAtLeast(0)
            groups.add(remaining.substring(start, end))
            end = start
        }
        return groups.reversed().joinToString(",") + "," + lastThree
    }
}
