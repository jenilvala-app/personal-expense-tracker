package com.jenil.expensetracker.features.home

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.BudgetLevel
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.features.ExpenseUiState
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.components.TransactionRow
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.buttons.IconButtonStyle
import dev.irisui.buttons.IrisIconButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme

/** Screen 3: Home — UPI, Cash, total balance, spent today, recent entries. */
@Composable
fun HomeScreen(
    uiState: ExpenseUiState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onOpenAddEntry: () -> Unit,
    onEditEntry: (String) -> Unit,
    onToggleBalancesHidden: () -> Unit = {},
    onOpenPendingSplits: () -> Unit = {},
) {
    val colors = IrisTheme.colors
    val categoryNames = remember(uiState.allCategories) {
        uiState.allCategories.associate { it.id to it.name }
    }
    val hidden = uiState.balancesHidden
    val totalColor = when {
        hidden -> colors.contentSecondary
        uiState.balances.totalBalancePaise < 0L -> colors.destructive
        else -> colors.content
    }
    val budgetStatus = remember(uiState.currentMonthSpentPaise, uiState.monthlyBudgetPaise) {
        uiState.monthlyBudgetPaise?.let {
            ReportsLogic.evaluateMonthlyBudget(uiState.currentMonthSpentPaise, it)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabLargeTitle(
                title = "Home",
                subtitle = if (uiState.authState.isGuest) "Guest: not backed up" else null,
                scrollOffset = scrollOffset,
            )
        }
        item {
            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IrisText(
                        "Total money",
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                    IrisIconButton(
                        icon = if (hidden) ExpenseIcons.EyeOpen else ExpenseIcons.EyeOff,
                        onClick = onToggleBalancesHidden,
                        contentDescription = if (hidden) "Show balances" else "Hide balances",
                        style = IconButtonStyle.Glass,
                        size = 34.dp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                IrisText(
                    if (hidden) "₹••••••" else MoneyRules.formatInr(uiState.balances.totalBalancePaise),
                    style = IrisTheme.typography.numeric.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = totalColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccountBalanceCard(
                    label = "UPI",
                    amountText = if (hidden) "₹••••" else MoneyRules.formatInr(uiState.balances.upiBalancePaise),
                    isNegative = !hidden && uiState.balances.upiBalancePaise < 0L,
                    icon = ExpenseIcons.Wallet,
                    iconTint = ExpenseSemanticColors.Upi,
                    modifier = Modifier.weight(1f),
                )
                AccountBalanceCard(
                    label = "Cash",
                    amountText = if (hidden) "₹••••" else MoneyRules.formatInr(uiState.balances.cashBalancePaise),
                    isNegative = !hidden && uiState.balances.cashBalancePaise < 0L,
                    icon = ExpenseIcons.Cash,
                    iconTint = ExpenseSemanticColors.Cash,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IrisIconTile(
                            icon = ExpenseIcons.Rupee,
                            color = ExpenseSemanticColors.Spend,
                            size = 38.dp,
                        )
                        Column {
                            IrisText("Spent today", style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
                            IrisText(
                                if (hidden) "₹••••" else MoneyRules.formatInr(uiState.spentTodayPaise),
                                style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
                if (budgetStatus != null) {
                    Spacer(Modifier.height(10.dp))
                    val budgetColor = when {
                        hidden -> colors.contentSecondary
                        budgetStatus.level == BudgetLevel.OVER_LIMIT -> ExpenseSemanticColors.Spend
                        budgetStatus.level == BudgetLevel.NEAR_LIMIT -> ExpenseSemanticColors.Warning
                        else -> colors.contentSecondary
                    }
                    IrisText(
                        text = if (hidden) "Monthly budget active" else budgetStatus.summaryText,
                        style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                        color = budgetColor,
                    )
                }
            }
        }
        if (uiState.pendingSplitOwedPaise > 0L) {
            item {
                IrisCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    onClick = onOpenPendingSplits,
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            IrisText(
                                "Owed to you (${uiState.pendingSplitCount})",
                                style = IrisTheme.typography.bodySmall,
                                color = colors.contentSecondary,
                            )
                            IrisText(
                                if (hidden) "₹••••" else MoneyRules.formatInr(uiState.pendingSplitOwedPaise),
                                style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                                color = ExpenseSemanticColors.Income,
                            )
                        }
                        IrisText(
                            "View & settle",
                            style = IrisTheme.typography.caption,
                            color = colors.contentSecondary,
                        )
                    }
                }
            }
        }
        item { IrisSectionHeader("Recent entries", topPadding = 12.dp) }
        if (uiState.recentTransactions.isEmpty()) {
            item {
                IrisCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    onClick = onOpenAddEntry,
                ) {
                    IrisText("No entries yet", style = IrisTheme.typography.headline)
                    Spacer(Modifier.height(2.dp))
                    IrisText(
                        "Tap + to add your first spend, money in, or transfer.",
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
            }
        } else {
            item {
                IrisGroupedList(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    dividerStart = 68.dp,
                ) {
                    for (entry in uiState.recentTransactions) {
                        item {
                            TransactionRow(
                                entry = entry,
                                categoryNames = categoryNames,
                                onClick = { onEditEntry(entry.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBalanceCard(
    label: String,
    amountText: String,
    isNegative: Boolean,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val amountColor = if (isNegative) colors.destructive else colors.content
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
            IrisText(label, style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
        }
        Spacer(Modifier.height(8.dp))
        IrisText(
            amountText,
            style = IrisTheme.typography.headline.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = amountColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
