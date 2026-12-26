package com.jenil.expensetracker.features.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.HistoryFilter
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.ReportsLogic
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.components.TransactionRow
import dev.irisui.buttons.IrisTextButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.inputs.IrisSearchBar
import dev.irisui.navigation.IrisChip
import dev.irisui.navigation.IrisChipRow
import java.time.LocalDate
import java.time.ZoneId

/** Screen 5: History — entries grouped by date, with note search and account/category/type filters. */
@Composable
fun HistoryScreen(
    transactions: List<ExpenseTransaction>,
    categories: List<Category>,
    allCategories: List<Category>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onEditEntry: (String) -> Unit,
    openPendingSplitsSignal: Int = 0,
) {
    val colors = IrisTheme.colors
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }
    val categoryNames = remember(allCategories) { allCategories.associate { it.id to it.name } }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedAccountName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTypeName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyWithReceipt by rememberSaveable { mutableStateOf(false) }
    var onlyPendingSplit by rememberSaveable { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(openPendingSplitsSignal) {
        if (openPendingSplitsSignal > 0) {
            onlyPendingSplit = true
            selectedTypeName = null
            selectedCategoryId = null
        }
    }

    val filter = HistoryFilter(
        query = query,
        account = selectedAccountName?.let { AccountType.valueOf(it) },
        categoryId = selectedCategoryId,
        type = selectedTypeName?.let { TransactionType.valueOf(it) },
        hasReceiptOnly = onlyWithReceipt,
        pendingSplitOnly = onlyPendingSplit,
    )
    val groups = remember(transactions, filter) {
        ReportsLogic.filterAndGroupTransactions(transactions, filter)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            TabLargeTitle(
                title = "History",
                scrollOffset = scrollOffset,
            )
        }
        item {
            IrisSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search note or location",
                glass = false,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            Spacer(Modifier.height(4.dp))
            IrisChipRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                item {
                    IrisChip(
                        text = "All accounts",
                        selected = filter.account == null,
                        onClick = { selectedAccountName = null },
                    )
                }
                item {
                    IrisChip(
                        text = "UPI",
                        selected = filter.account == AccountType.UPI,
                        onClick = { selectedAccountName = AccountType.UPI.name },
                    )
                }
                item {
                    IrisChip(
                        text = "Cash",
                        selected = filter.account == AccountType.CASH,
                        onClick = { selectedAccountName = AccountType.CASH.name },
                    )
                }
                item {
                    IrisChip(
                        text = "Has bill",
                        selected = filter.hasReceiptOnly,
                        onClick = { onlyWithReceipt = !onlyWithReceipt },
                    )
                }
                item {
                    IrisChip(
                        text = "Owed to me",
                        selected = filter.pendingSplitOnly,
                        onClick = { onlyPendingSplit = !onlyPendingSplit },
                    )
                }
                item {
                    IrisChip(
                        text = "Spend",
                        selected = filter.type == TransactionType.DEBIT,
                        onClick = {
                            selectedTypeName = if (filter.type == TransactionType.DEBIT) null else TransactionType.DEBIT.name
                        },
                    )
                }
                item {
                    IrisChip(
                        text = "Money In",
                        selected = filter.type == TransactionType.CREDIT,
                        onClick = {
                            selectedTypeName = if (filter.type == TransactionType.CREDIT) null else TransactionType.CREDIT.name
                            if (selectedTypeName != null) selectedCategoryId = null
                        },
                    )
                }
                item {
                    IrisChip(
                        text = "Transfer",
                        selected = filter.type == TransactionType.TRANSFER,
                        onClick = {
                            selectedTypeName = if (filter.type == TransactionType.TRANSFER) null else TransactionType.TRANSFER.name
                            if (selectedTypeName != null) selectedCategoryId = null
                        },
                    )
                }
                item {
                    IrisChip(
                        text = "Opening",
                        selected = filter.type == TransactionType.OPENING,
                        onClick = {
                            selectedTypeName = if (filter.type == TransactionType.OPENING) null else TransactionType.OPENING.name
                            if (selectedTypeName != null) selectedCategoryId = null
                        },
                    )
                }
            }
        }
        if (filter.type == null || filter.type == TransactionType.DEBIT) {
            item {
                IrisChipRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    item {
                        IrisChip(
                            text = "All categories",
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                        )
                    }
                    items(categories.size) { index ->
                        val cat = categories[index]
                        IrisChip(
                            text = cat.name,
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                            },
                        )
                    }
                }
            }
        }
        if (filter.isActive) {
            item {
                IrisTextButton(
                    text = "Clear filters",
                    onClick = {
                        query = ""
                        selectedAccountName = null
                        selectedTypeName = null
                        selectedCategoryId = null
                        onlyWithReceipt = false
                        onlyPendingSplit = false
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        if (groups.isEmpty()) {
            item {
                IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    IrisText(
                        if (filter.isActive) "No matching entries" else "No entries yet",
                        style = IrisTheme.typography.headline,
                    )
                    Spacer(Modifier.height(2.dp))
                    IrisText(
                        if (filter.isActive) {
                            "Try a different search or clear filters."
                        } else {
                            "Entries you add will appear here grouped by date."
                        },
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
            }
        } else {
            groups.forEach { group ->
                val dateLabel = ReportsLogic.formatGroupDate(group.date, today)
                val headerTrailing = if (group.totalSpentPaise > 0L) {
                    "Spent ${MoneyRules.formatInr(group.totalSpentPaise)}"
                } else {
                    null
                }
                item(key = "header_${group.date}") {
                    IrisSectionHeader(
                        text = dateLabel,
                        topPadding = 12.dp,
                        trailing = if (headerTrailing != null) {
                            {
                                IrisText(
                                    headerTrailing,
                                    style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                    color = colors.contentSecondary,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
                item(key = "group_${group.date}") {
                    IrisGroupedList(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        dividerStart = 68.dp,
                    ) {
                        for (entry in group.entries) {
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
}
