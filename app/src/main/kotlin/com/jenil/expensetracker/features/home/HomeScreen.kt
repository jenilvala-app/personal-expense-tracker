package com.jenil.expensetracker.features.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.PlaceholderCard
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme

/** Screen 3: Home — UPI, Cash, total balance, spent today, recent entries (wired in Phase 3). */
@Composable
fun HomeScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onOpenAddEntry: () -> Unit,
) {
    val colors = IrisTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabLargeTitle(
                title = "Home",
                scrollOffset = scrollOffset,
            )
        }
        item {
            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                IrisText("Total balance", style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
                IrisText("—", style = IrisTheme.typography.numeric)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IrisCard(modifier = Modifier.weight(1f)) {
                    IrisText("UPI balance", style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
                    IrisText("—", style = IrisTheme.typography.title)
                }
                IrisCard(modifier = Modifier.weight(1f)) {
                    IrisText("Cash balance", style = IrisTheme.typography.bodySmall, color = colors.contentSecondary)
                    IrisText("—", style = IrisTheme.typography.title)
                }
            }
        }
        item {
            PlaceholderCard(
                title = "Spent today",
                subtitle = "Shown once entries are connected in Phase 3.",
                icon = ExpenseIcons.Rupee,
                iconTint = ExpenseSemanticColors.Spend,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item { IrisSectionHeader("Recent entries", topPadding = 12.dp) }
        item {
            IrisCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                onClick = onOpenAddEntry,
            ) {
                IrisText("No entries yet", style = IrisTheme.typography.headline)
                IrisText(
                    "Tap + to open the Add entry screen.",
                    style = IrisTheme.typography.bodySmall,
                    color = colors.contentSecondary,
                )
            }
        }
    }
}
