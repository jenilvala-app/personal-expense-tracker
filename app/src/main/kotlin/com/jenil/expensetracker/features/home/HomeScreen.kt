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
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.RecurringBillRules
import com.jenil.expensetracker.features.ExpenseUiState
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.components.TransactionRow
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import java.time.LocalDate
import java.time.ZoneId

/** Screen 3: Home — UPI, Cash, total balance, spent today, recent entries. */
@Composable
fun HomeScreen(
    uiState: ExpenseUiState,
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onOpenAddEntry: () -> Unit,
    onEditEntry: (String) -> Unit,
    onOpenFixedBills: () -> Unit = {},
) {
    val colors = IrisTheme.colors
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }
    val dueBills = remember(uiState.recurringBills, today) {
        uiState.recurringBills.filter { RecurringBillRules.isDueOrOverdue(it, today) }
    }
    val categoryNames = remember(uiState.allCategories) {
        uiState.allCategories.associate { it.id to it.name }
    }
    val totalColor = if (uiState.balances.totalBalancePaise < 0L) colors.destructive else colors.content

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
                IrisText(
                    "Total money",
                    style = IrisTheme.typography.bodySmall,
                    color = colors.contentSecondary,
                )
                Spacer(Modifier.height(4.dp))
                IrisText(
                    MoneyRules.formatInr(uiState.balances.totalBalancePaise),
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
                    amountPaise = uiState.balances.upiBalancePaise,
                    icon = ExpenseIcons.Wallet,
                    iconTint = ExpenseSemanticColors.Upi,
                    modifier = Modifier.weight(1f),
                )
                AccountBalanceCard(
                    label = "Cash",
                    amountPaise = uiState.balances.cashBalancePaise,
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
                                MoneyRules.formatInr(uiState.spentTodayPaise),
                                style = IrisTheme.typography.headline.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }
        }
        if (dueBills.isNotEmpty()) {
            item {
                IrisCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    onClick = onOpenFixedBills,
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            IrisIconTile(
                                icon = ExpenseIcons.Calendar,
                                color = ExpenseSemanticColors.Warning,
                                size = 36.dp,
                            )
                            Column {
                                IrisText(
                                    "${dueBills.size} fixed ${if (dueBills.size == 1) "bill" else "bills"} due",
                                    style = IrisTheme.typography.headline,
                                )
                                IrisText(
                                    dueBills.take(2).joinToString(", ") { it.name },
                                    style = IrisTheme.typography.bodySmall,
                                    color = colors.contentSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IrisIcon(
                            IrisIcons.ChevronRight,
                            null,
                            tint = colors.contentTertiary,
                            size = 20.dp,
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
    amountPaise: Long,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val amountColor = if (amountPaise < 0L) colors.destructive else colors.content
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
            MoneyRules.formatInr(amountPaise),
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
