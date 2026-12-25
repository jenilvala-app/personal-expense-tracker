package com.jenil.expensetracker.features.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import dev.irisui.content.IrisSectionHeader

/** Screen 5: History — all entries grouped by date with search and filters (wired in Phase 4). */
@Composable
fun HistoryScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabLargeTitle(
                title = "History",
                scrollOffset = scrollOffset,
            )
        }
        item { IrisSectionHeader("Search & filters", topPadding = 0.dp) }
        item {
            PlaceholderCard(
                title = "All entries",
                subtitle = "Search by note and filter by account, category, or type in Phase 4.",
                icon = ExpenseIcons.History,
                iconTint = ExpenseSemanticColors.Total,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
