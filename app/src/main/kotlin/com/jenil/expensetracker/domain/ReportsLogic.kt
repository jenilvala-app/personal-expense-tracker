package com.jenil.expensetracker.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Filter criteria for the History screen. */
data class HistoryFilter(
    val query: String = "",
    val account: AccountType? = null,
    val categoryId: String? = null,
    val type: TransactionType? = null,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || account != null || categoryId != null || type != null
}

/** One calendar day section in the History list. */
data class DateTransactionGroup(
    val date: LocalDate,
    val totalSpentPaise: Long,
    val entries: List<ExpenseTransaction>,
)

/** Available report period tabs. */
enum class ReportPeriodType(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    CUSTOM("Custom"),
}

/** Inclusive local-date window `[startDate, endDate]`. */
data class PeriodWindow(
    val type: ReportPeriodType,
    val startDate: LocalDate,
    val endDate: LocalDate,
) {
    init {
        require(!endDate.isBefore(startDate)) { "End date cannot be before start date." }
    }

    val dayCount: Long
        get() = ChronoUnit.DAYS.between(startDate, endDate) + 1L

    fun bounds(zone: ZoneId = ZoneId.systemDefault()): DateRangeBounds =
        MoneyRules.customRange(startDate, endDate, zone)

    fun shift(delta: Int): PeriodWindow = when (type) {
        ReportPeriodType.DAY -> {
            val d = startDate.plusDays(delta.toLong())
            PeriodWindow(type, d, d)
        }
        ReportPeriodType.WEEK -> {
            val monday = startDate.plusWeeks(delta.toLong())
            PeriodWindow(type, monday, monday.plusDays(6))
        }
        ReportPeriodType.MONTH -> {
            val ym = YearMonth.from(startDate).plusMonths(delta.toLong())
            PeriodWindow(type, ym.atDay(1), ym.atEndOfMonth())
        }
        ReportPeriodType.YEAR -> {
            val year = startDate.year + delta
            PeriodWindow(type, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        }
        ReportPeriodType.CUSTOM -> {
            val span = dayCount * delta.toLong()
            PeriodWindow(type, startDate.plusDays(span), endDate.plusDays(span))
        }
    }

    fun previousWindow(): PeriodWindow = shift(-1)

    companion object {
        fun forDate(type: ReportPeriodType, anchor: LocalDate): PeriodWindow = when (type) {
            ReportPeriodType.DAY -> PeriodWindow(type, anchor, anchor)
            ReportPeriodType.WEEK -> {
                val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                PeriodWindow(type, monday, monday.plusDays(6))
            }
            ReportPeriodType.MONTH -> {
                val ym = YearMonth.from(anchor)
                PeriodWindow(type, ym.atDay(1), ym.atEndOfMonth())
            }
            ReportPeriodType.YEAR -> PeriodWindow(
                type,
                LocalDate.of(anchor.year, 1, 1),
                LocalDate.of(anchor.year, 12, 31),
            )
            ReportPeriodType.CUSTOM -> PeriodWindow(type, anchor.minusDays(6), anchor)
        }
    }
}

/** Category spending row inside a report or fixed-bills split. */
data class CategorySpend(
    val categoryId: String,
    val categoryName: String,
    val amountPaise: Long,
    val share: Float,
    val percent: Int = 0,
    val entryCount: Int = 0,
)

/** Summary of active fixed/recurring bills (monthly equivalent + due counts + category split). */
data class FixedBillsSummary(
    val totalActiveBills: Int,
    val monthlyEquivalentPaise: Long,
    val dueNowCount: Int,
    val upcomingCount: Int,
    val categoryBreakdown: List<CategorySpend>,
)

/** Single bar inside the simple spending chart. */
data class ChartBucket(
    val label: String,
    val spentPaise: Long,
)

/** Complete calculated report for one [PeriodWindow]. */
data class PeriodReport(
    val window: PeriodWindow,
    val previousWindow: PeriodWindow,
    val periodLabel: String,
    val totalSpentPaise: Long,
    val totalIncomePaise: Long,
    val spentByUpiPaise: Long,
    val spentByCashPaise: Long,
    val dailyAveragePaise: Long,
    val previousPeriodSpentPaise: Long,
    val comparisonDeltaPaise: Long,
    val comparisonText: String,
    val categoryBreakdown: List<CategorySpend>,
    val chartBuckets: List<ChartBucket>,
)

/** Pure History filtering/grouping and Reports calculation logic. */
object ReportsLogic {
    private val fullDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val shortDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val dayHeaderFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val dayShortFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val dayNumFmt = DateTimeFormatter.ofPattern("d", Locale.ENGLISH)

    fun filterAndGroupTransactions(
        transactions: Iterable<ExpenseTransaction>,
        filter: HistoryFilter,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<DateTransactionGroup> {
        val needle = filter.query.trim().lowercase(Locale.ENGLISH)
        val filtered = transactions.filter { entry ->
            if (entry.deleted) return@filter false
            if (needle.isNotEmpty()) {
                val matchesNote = entry.note?.lowercase(Locale.ENGLISH)?.contains(needle) == true
                val matchesLocation = entry.locationName?.lowercase(Locale.ENGLISH)?.contains(needle) == true
                if (!matchesNote && !matchesLocation) return@filter false
            }
            if (filter.account != null) {
                val matchesAccount = entry.account == filter.account || entry.toAccount == filter.account
                if (!matchesAccount) return@filter false
            }
            if (filter.categoryId != null && entry.categoryId != filter.categoryId) {
                return@filter false
            }
            if (filter.type != null && entry.type != filter.type) {
                return@filter false
            }
            true
        }

        val grouped = filtered.groupBy { entry ->
            Instant.ofEpochMilli(entry.dateTimeMillis).atZone(zone).toLocalDate()
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, list) ->
                val ordered = list.sortedWith(
                    compareByDescending<ExpenseTransaction> { it.dateTimeMillis }
                        .thenByDescending { it.createdAtMillis }
                        .thenBy { it.id },
                )
                val spent = ordered
                    .filter { it.type == TransactionType.DEBIT }
                    .sumOf { it.amountPaise }
                DateTransactionGroup(date = date, totalSpentPaise = spent, entries = ordered)
            }
    }

    fun formatGroupDate(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(dayHeaderFmt)
    }

    fun formatPeriodLabel(window: PeriodWindow): String = when (window.type) {
        ReportPeriodType.DAY -> window.startDate.format(fullDateFmt)
        ReportPeriodType.WEEK -> {
            if (window.startDate.year == window.endDate.year) {
                "${window.startDate.format(shortDateFmt)} – ${window.endDate.format(fullDateFmt)}"
            } else {
                "${window.startDate.format(fullDateFmt)} – ${window.endDate.format(fullDateFmt)}"
            }
        }
        ReportPeriodType.MONTH -> YearMonth.from(window.startDate).format(monthYearFmt)
        ReportPeriodType.YEAR -> window.startDate.year.toString()
        ReportPeriodType.CUSTOM -> {
            if (window.startDate == window.endDate) {
                window.startDate.format(fullDateFmt)
            } else {
                "${window.startDate.format(shortDateFmt)} – ${window.endDate.format(fullDateFmt)}"
            }
        }
    }

    fun buildReport(
        transactions: Iterable<ExpenseTransaction>,
        categories: List<Category>,
        window: PeriodWindow,
        zone: ZoneId = ZoneId.systemDefault(),
    ): PeriodReport {
        val currentEntries = MoneyRules.filterByRange(transactions, window.bounds(zone))
        val prevWindow = window.previousWindow()
        val prevEntries = MoneyRules.filterByRange(transactions, prevWindow.bounds(zone))

        var totalSpent = 0L
        var totalIncome = 0L
        var spentUpi = 0L
        var spentCash = 0L
        val categoryTotals = linkedMapOf<String, Long>()
        val categoryCounts = linkedMapOf<String, Int>()
        val categoryNames = categories.associate { it.id to it.name }

        for (entry in currentEntries) {
            when (entry.type) {
                TransactionType.DEBIT -> {
                    totalSpent += entry.amountPaise
                    if (entry.account == AccountType.UPI) spentUpi += entry.amountPaise else spentCash += entry.amountPaise
                    val catId = entry.categoryId ?: "cat_other"
                    categoryTotals[catId] = (categoryTotals[catId] ?: 0L) + entry.amountPaise
                    categoryCounts[catId] = (categoryCounts[catId] ?: 0) + 1
                }
                TransactionType.CREDIT -> {
                    totalIncome += entry.amountPaise
                }
                TransactionType.TRANSFER, TransactionType.OPENING -> Unit
            }
        }

        val prevSpent = prevEntries
            .filter { it.type == TransactionType.DEBIT }
            .sumOf { it.amountPaise }
        val delta = totalSpent - prevSpent
        val days = window.dayCount
        val dailyAvg = if (days > 0L) (totalSpent + days / 2L) / days else 0L

        val breakdown = categoryTotals.entries
            .sortedByDescending { it.value }
            .map { (catId, amount) ->
                val share = if (totalSpent > 0L) amount.toFloat() / totalSpent.toFloat() else 0f
                val pct = if (totalSpent > 0L) ((amount * 100L + totalSpent / 2L) / totalSpent).toInt() else 0
                CategorySpend(
                    categoryId = catId,
                    categoryName = categoryNames[catId] ?: "Other",
                    amountPaise = amount,
                    share = share,
                    percent = pct,
                    entryCount = categoryCounts[catId] ?: 0,
                )
            }

        val buckets = buildChartBuckets(
            debits = currentEntries.filter { it.type == TransactionType.DEBIT },
            window = window,
            zone = zone,
        )

        return PeriodReport(
            window = window,
            previousWindow = prevWindow,
            periodLabel = formatPeriodLabel(window),
            totalSpentPaise = totalSpent,
            totalIncomePaise = totalIncome,
            spentByUpiPaise = spentUpi,
            spentByCashPaise = spentCash,
            dailyAveragePaise = dailyAvg,
            previousPeriodSpentPaise = prevSpent,
            comparisonDeltaPaise = delta,
            comparisonText = formatComparison(delta, window.type),
            categoryBreakdown = breakdown,
            chartBuckets = buckets,
        )
    }

    /** Computes monthly-equivalent total and category-wise split of active fixed/recurring bills. */
    fun buildFixedBillsSummary(
        bills: List<RecurringBill>,
        categories: List<Category>,
        today: LocalDate,
    ): FixedBillsSummary {
        val active = bills.filter { !it.deleted }
        val catNames = categories.associate { it.id to it.name }
        val totals = linkedMapOf<String, Long>()
        val counts = linkedMapOf<String, Int>()
        var monthlyTotal = 0L
        var dueNow = 0
        var upcoming = 0

        for (bill in active) {
            val eq = RecurringBillRules.monthlyEquivalentPaise(bill)
            monthlyTotal += eq
            totals[bill.categoryId] = (totals[bill.categoryId] ?: 0L) + eq
            counts[bill.categoryId] = (counts[bill.categoryId] ?: 0) + 1
            if (RecurringBillRules.isDueOrOverdue(bill, today)) dueNow++
            else if (RecurringBillRules.isDueSoon(bill, today, withinDays = 7L)) upcoming++
        }

        val breakdown = totals.entries
            .sortedByDescending { it.value }
            .map { (catId, monthlyAmount) ->
                val share = if (monthlyTotal > 0L) monthlyAmount.toFloat() / monthlyTotal.toFloat() else 0f
                val pct = if (monthlyTotal > 0L) ((monthlyAmount * 100L + monthlyTotal / 2L) / monthlyTotal).toInt() else 0
                CategorySpend(
                    categoryId = catId,
                    categoryName = catNames[catId] ?: "Other",
                    amountPaise = monthlyAmount,
                    share = share,
                    percent = pct,
                    entryCount = counts[catId] ?: 0,
                )
            }

        return FixedBillsSummary(
            totalActiveBills = active.size,
            monthlyEquivalentPaise = monthlyTotal,
            dueNowCount = dueNow,
            upcomingCount = upcoming,
            categoryBreakdown = breakdown,
        )
    }

    private fun formatComparison(deltaPaise: Long, type: ReportPeriodType): String {
        val periodName = when (type) {
            ReportPeriodType.DAY -> "yesterday"
            ReportPeriodType.WEEK -> "last week"
            ReportPeriodType.MONTH -> "last month"
            ReportPeriodType.YEAR -> "last year"
            ReportPeriodType.CUSTOM -> "previous period"
        }
        return when {
            deltaPaise > 0L -> "${MoneyRules.formatInr(deltaPaise)} more than $periodName"
            deltaPaise < 0L -> "${MoneyRules.formatInr(-deltaPaise)} less than $periodName"
            else -> "Same as $periodName"
        }
    }

    private fun buildChartBuckets(
        debits: List<ExpenseTransaction>,
        window: PeriodWindow,
        zone: ZoneId,
    ): List<ChartBucket> = when (window.type) {
        ReportPeriodType.DAY -> {
            val labels = listOf("12a", "4a", "8a", "12p", "4p", "8p")
            val sums = LongArray(6)
            for (d in debits) {
                val hour = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).hour
                val idx = (hour / 4).coerceIn(0, 5)
                sums[idx] += d.amountPaise
            }
            labels.mapIndexed { i, label -> ChartBucket(label, sums[i]) }
        }
        ReportPeriodType.WEEK -> {
            val sums = LongArray(7)
            for (d in debits) {
                val date = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).toLocalDate()
                val idx = ChronoUnit.DAYS.between(window.startDate, date).toInt().coerceIn(0, 6)
                sums[idx] += d.amountPaise
            }
            (0..6).map { offset ->
                val date = window.startDate.plusDays(offset.toLong())
                ChartBucket(date.format(dayShortFmt), sums[offset])
            }
        }
        ReportPeriodType.MONTH -> {
            val daysInMonth = window.dayCount.toInt()
            val bucketCount = ((daysInMonth - 1) / 7) + 1
            val sums = LongArray(bucketCount)
            for (d in debits) {
                val dom = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).dayOfMonth
                val idx = ((dom - 1) / 7).coerceIn(0, bucketCount - 1)
                sums[idx] += d.amountPaise
            }
            (0 until bucketCount).map { i ->
                val startDay = i * 7 + 1
                ChartBucket("D$startDay", sums[i])
            }
        }
        ReportPeriodType.YEAR -> {
            val labels = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
            val sums = LongArray(12)
            for (d in debits) {
                val month = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).monthValue
                sums[(month - 1).coerceIn(0, 11)] += d.amountPaise
            }
            labels.mapIndexed { i, label -> ChartBucket(label, sums[i]) }
        }
        ReportPeriodType.CUSTOM -> {
            val days = window.dayCount.toInt()
            if (days <= 7) {
                val sums = LongArray(days)
                for (d in debits) {
                    val date = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).toLocalDate()
                    val idx = ChronoUnit.DAYS.between(window.startDate, date).toInt().coerceIn(0, days - 1)
                    sums[idx] += d.amountPaise
                }
                (0 until days).map { offset ->
                    val date = window.startDate.plusDays(offset.toLong())
                    ChartBucket(date.format(dayNumFmt), sums[offset])
                }
            } else {
                val bucketCount = 6
                val sums = LongArray(bucketCount)
                for (d in debits) {
                    val date = Instant.ofEpochMilli(d.dateTimeMillis).atZone(zone).toLocalDate()
                    val dayIdx = ChronoUnit.DAYS.between(window.startDate, date).coerceIn(0L, days - 1L)
                    val idx = ((dayIdx * bucketCount) / days).toInt().coerceIn(0, bucketCount - 1)
                    sums[idx] += d.amountPaise
                }
                (0 until bucketCount).map { i ->
                    val dayOffset = (i.toLong() * days) / bucketCount
                    val date = window.startDate.plusDays(dayOffset)
                    ChartBucket(date.format(dayNumFmt), sums[i])
                }
            }
        }
    }
}
