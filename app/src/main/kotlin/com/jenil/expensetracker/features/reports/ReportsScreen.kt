package com.jenil.expensetracker.features.reports

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ChartBucket
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.PeriodWindow
import com.jenil.expensetracker.domain.RecurringBill
import com.jenil.expensetracker.domain.ReportPeriodType
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import com.jenil.expensetracker.ui.theme.TransactionVisuals
import dev.irisui.buttons.IconButtonStyle
import dev.irisui.buttons.IrisIconButton
import dev.irisui.buttons.IrisTextButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisDivider
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.irisClickable
import dev.irisui.inputs.IrisProgressBar
import dev.irisui.navigation.IrisChip
import dev.irisui.navigation.IrisChipRow
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val pickerDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Screen 6: Reports — Day/Week/Month/Year/Custom, category-wise bill split, and fixed recurring bills. */
@Composable
fun ReportsScreen(
    transactions: List<ExpenseTransaction>,
    categories: List<Category>,
    recurringBills: List<RecurringBill> = emptyList(),
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onOpenFixedBills: () -> Unit = {},
    onEditEntry: (String) -> Unit = {},
) {
    val colors = IrisTheme.colors
    val context = LocalContext.current
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }

    var selectedTypeName by rememberSaveable { mutableStateOf(ReportPeriodType.MONTH.name) }
    val selectedType = ReportPeriodType.valueOf(selectedTypeName)
    var periodOffsetDaysStart by rememberSaveable { mutableStateOf(PeriodWindow.forDate(ReportPeriodType.MONTH, today).startDate.toEpochDay()) }
    var periodOffsetDaysEnd by rememberSaveable { mutableStateOf(PeriodWindow.forDate(ReportPeriodType.MONTH, today).endDate.toEpochDay()) }

    val window = remember(selectedType, periodOffsetDaysStart, periodOffsetDaysEnd) {
        val start = LocalDate.ofEpochDay(periodOffsetDaysStart)
        val end = LocalDate.ofEpochDay(periodOffsetDaysEnd)
        if (end.isBefore(start)) PeriodWindow(selectedType, start, start) else PeriodWindow(selectedType, start, end)
    }

    fun selectPeriodType(type: ReportPeriodType) {
        val next = PeriodWindow.forDate(type, today)
        selectedTypeName = type.name
        periodOffsetDaysStart = next.startDate.toEpochDay()
        periodOffsetDaysEnd = next.endDate.toEpochDay()
    }

    fun shiftPeriod(delta: Int) {
        val next = window.shift(delta)
        periodOffsetDaysStart = next.startDate.toEpochDay()
        periodOffsetDaysEnd = next.endDate.toEpochDay()
    }

    fun pickDate(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                onPicked(LocalDate.of(year, monthZeroBased + 1, dayOfMonth))
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }

    val report = remember(transactions, categories, window) {
        ReportsLogic.buildReport(transactions, categories, window)
    }
    val fixedSummary = remember(recurringBills, categories, today) {
        ReportsLogic.buildFixedBillsSummary(recurringBills, categories, today)
    }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val periodDebitsByCategory = remember(transactions, window) {
        MoneyRules.filterByRange(transactions, window.bounds())
            .filter { it.type == TransactionType.DEBIT }
            .groupBy { it.categoryId ?: "cat_other" }
    }
    var expandedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }

    val comparisonColor = when {
        report.comparisonDeltaPaise > 0L -> ExpenseSemanticColors.Spend
        report.comparisonDeltaPaise < 0L -> ExpenseSemanticColors.Income
        else -> colors.contentSecondary
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabLargeTitle(
                title = "Reports",
                scrollOffset = scrollOffset,
            )
        }
        item {
            IrisChipRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                items(ReportPeriodType.entries.size) { index ->
                    val type = ReportPeriodType.entries[index]
                    IrisChip(
                        text = type.label,
                        selected = type == selectedType,
                        onClick = { selectPeriodType(type) },
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IrisIconButton(
                    icon = ExpenseIcons.ChevronLeft,
                    onClick = { shiftPeriod(-1) },
                    contentDescription = "Previous period",
                    style = IconButtonStyle.Glass,
                    size = 38.dp,
                )
                IrisText(
                    text = report.periodLabel,
                    style = IrisTheme.typography.headline,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IrisIconButton(
                    icon = IrisIcons.ChevronRight,
                    onClick = { shiftPeriod(1) },
                    contentDescription = "Next period",
                    style = IconButtonStyle.Glass,
                    size = 38.dp,
                )
            }
        }
        if (selectedType == ReportPeriodType.CUSTOM) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IrisCard(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            pickDate(window.startDate) { chosen ->
                                periodOffsetDaysStart = chosen.toEpochDay()
                                if (window.endDate.isBefore(chosen)) {
                                    periodOffsetDaysEnd = chosen.toEpochDay()
                                }
                            }
                        },
                    ) {
                        IrisText("Start date", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                        Spacer(Modifier.height(2.dp))
                        IrisText(window.startDate.format(pickerDateFmt), style = IrisTheme.typography.label)
                    }
                    IrisCard(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            pickDate(window.endDate) { chosen ->
                                if (chosen.isBefore(window.startDate)) {
                                    periodOffsetDaysStart = chosen.toEpochDay()
                                }
                                periodOffsetDaysEnd = chosen.toEpochDay()
                            }
                        },
                    ) {
                        IrisText("End date", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                        Spacer(Modifier.height(2.dp))
                        IrisText(window.endDate.format(pickerDateFmt), style = IrisTheme.typography.label)
                    }
                }
            }
        }

        item {
            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                IrisText("Total spent", style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
                Spacer(Modifier.height(4.dp))
                IrisText(
                    MoneyRules.formatInr(report.totalSpentPaise),
                    style = IrisTheme.typography.numeric.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Spacer(Modifier.height(4.dp))
                IrisText(
                    report.comparisonText,
                    style = IrisTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = comparisonColor,
                )
                Spacer(Modifier.height(14.dp))
                IrisDivider()
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        IrisText("Money in", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                        IrisText(
                            MoneyRules.formatInr(report.totalIncomePaise),
                            style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                            color = ExpenseSemanticColors.Income,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        IrisText("Daily average", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                        IrisText(
                            MoneyRules.formatInr(report.dailyAveragePaise),
                            style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpentAccountCard(
                    label = "Spent by UPI",
                    amountPaise = report.spentByUpiPaise,
                    icon = ExpenseIcons.Wallet,
                    iconTint = ExpenseSemanticColors.Upi,
                    modifier = Modifier.weight(1f),
                )
                SpentAccountCard(
                    label = "Spent by Cash",
                    amountPaise = report.spentByCashPaise,
                    icon = ExpenseIcons.Cash,
                    iconTint = ExpenseSemanticColors.Cash,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            SpendingBarChartCard(
                buckets = report.chartBuckets,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        item { IrisSectionHeader("Category-wise split", topPadding = 8.dp) }
        if (report.categoryBreakdown.isEmpty()) {
            item {
                IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    IrisText(
                        "No spending in this period",
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
            }
        } else {
            item {
                IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (row in report.categoryBreakdown) {
                            val isExpanded = expandedCategoryId == row.categoryId
                            val catEntries = periodDebitsByCategory[row.categoryId].orEmpty()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(IrisTheme.shapes.small)
                                    .irisClickable(onClick = {
                                        expandedCategoryId = if (isExpanded) null else row.categoryId
                                    })
                                    .padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        IrisIconTile(
                                            icon = IrisIcons.Grid,
                                            color = TransactionVisuals.categoryColor(row.categoryId),
                                            size = 28.dp,
                                        )
                                        Column {
                                            IrisText(
                                                row.categoryName,
                                                style = IrisTheme.typography.body,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            IrisText(
                                                "${row.entryCount} ${if (row.entryCount == 1) "entry" else "entries"} · ${row.percent}%",
                                                style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                                color = colors.contentSecondary,
                                            )
                                        }
                                    }
                                    IrisText(
                                        MoneyRules.formatInr(row.amountPaise),
                                        style = IrisTheme.typography.label.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = colors.content,
                                    )
                                }
                                IrisProgressBar(
                                    progress = row.share,
                                    color = colors.accent,
                                    trackColor = colors.trackEmpty,
                                )
                                AnimatedVisibility(visible = isExpanded && catEntries.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 38.dp, top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        for (entry in catEntries.take(8)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(IrisTheme.shapes.small)
                                                    .irisClickable(onClick = { onEditEntry(entry.id) })
                                                    .padding(vertical = 3.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                                    IrisText(
                                                        TransactionVisuals.displayTitle(entry, categoryNames),
                                                        style = IrisTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    IrisText(
                                                        DateFormatting.formatDate(entry.dateTimeMillis),
                                                        style = IrisTheme.typography.caption,
                                                        color = colors.contentTertiary,
                                                    )
                                                }
                                                IrisText(
                                                    MoneyRules.formatInr(entry.amountPaise),
                                                    style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                                    color = colors.contentSecondary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { IrisSectionHeader("Fixed bills (monthly split)", topPadding = 12.dp) }
        item {
            IrisCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                onClick = onOpenFixedBills,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IrisIconTile(
                            icon = ExpenseIcons.Calendar,
                            color = ExpenseSemanticColors.Reports,
                            size = 34.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            IrisText(
                                if (fixedSummary.totalActiveBills == 0) {
                                    "Set up fixed bills"
                                } else if (fixedSummary.monthlyEquivalentPaise == 0L) {
                                    "Variable bills active"
                                } else {
                                    "~${MoneyRules.formatInr(fixedSummary.monthlyEquivalentPaise)} / mo"
                                },
                                style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IrisText(
                                if (fixedSummary.totalActiveBills == 0) {
                                    "Electricity (every 2 mo), Grocery, Wi-Fi, Rent"
                                } else {
                                    buildString {
                                        append("${fixedSummary.totalActiveBills} recurring")
                                        if (fixedSummary.dueNowCount > 0) append(" · ${fixedSummary.dueNowCount} due now")
                                        else if (fixedSummary.upcomingCount > 0) append(" · ${fixedSummary.upcomingCount} due soon")
                                    }
                                },
                                style = IrisTheme.typography.caption,
                                color = if (fixedSummary.dueNowCount > 0) colors.destructive else colors.contentSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IrisTextButton(
                        text = if (fixedSummary.totalActiveBills == 0) "Add" else "Manage",
                        onClick = onOpenFixedBills,
                        color = colors.content,
                    )
                }

                if (fixedSummary.categoryBreakdown.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    IrisDivider()
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (row in fixedSummary.categoryBreakdown) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IrisText(
                                        "${row.categoryName} (${row.percent}%)",
                                        style = IrisTheme.typography.bodySmall,
                                    )
                                    IrisText(
                                        "${MoneyRules.formatInr(row.amountPaise)}/mo",
                                        style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                        color = colors.contentSecondary,
                                    )
                                }
                                IrisProgressBar(
                                    progress = row.share,
                                    color = colors.accent,
                                    trackColor = colors.trackEmpty,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpentAccountCard(
    label: String,
    amountPaise: Long,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    IrisCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IrisIconTile(
                icon = icon,
                color = iconTint,
                size = 28.dp,
            )
            IrisText(label, style = IrisTheme.typography.caption, color = colors.contentSecondary)
        }
        Spacer(Modifier.height(8.dp))
        IrisText(
            MoneyRules.formatInr(amountPaise),
            style = IrisTheme.typography.headline.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpendingBarChartCard(
    buckets: List<ChartBucket>,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val maxVal = remember(buckets) { buckets.maxOfOrNull { it.spentPaise } ?: 0L }
    IrisCard(modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IrisText("Spending trend", style = IrisTheme.typography.headline)
            if (maxVal > 0L) {
                IrisText(
                    "Peak ${MoneyRules.formatInr(maxVal)}",
                    style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                    color = colors.contentSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            val count = buckets.size
            if (count == 0) return@Canvas
            val baselineY = size.height - 2.dp.toPx()
            drawLine(
                color = colors.divider,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx(),
            )
            val slot = size.width / count.toFloat()
            val barWidth = (slot * 0.56f).coerceIn(8.dp.toPx(), 28.dp.toPx())
            val maxBarHeight = baselineY - 8.dp.toPx()
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            buckets.forEachIndexed { idx, bucket ->
                val centerX = slot * idx + slot / 2f
                val left = centerX - barWidth / 2f
                if (maxVal > 0L && bucket.spentPaise > 0L) {
                    val h = (maxBarHeight * (bucket.spentPaise.toFloat() / maxVal.toFloat()))
                        .coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(left, baselineY - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                } else {
                    drawRoundRect(
                        color = colors.trackEmpty,
                        topLeft = Offset(left, baselineY - 3.dp.toPx()),
                        size = Size(barWidth, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            for (bucket in buckets) {
                IrisText(
                    text = bucket.label,
                    modifier = Modifier.weight(1f),
                    style = IrisTheme.typography.tabLabel,
                    color = colors.contentSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
