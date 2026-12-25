package com.jenil.expensetracker.features.reports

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

/** Screen 6: Reports — Day, Week, Month, Year, Custom summaries & chart (wired in Phase 4). */
@Composable
fun ReportsScreen(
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
                title = "Reports",
                scrollOffset = scrollOffset,
            )
        }
        item { IrisSectionHeader("Periods", topPadding = 0.dp) }
        item {
            PlaceholderCard(
                title = "Day, Week, Month, Year, Custom",
                subtitle = "Totals, UPI/Cash split, category breakdown, comparison, and chart arrive in Phase 4.",
                icon = ExpenseIcons.Reports,
                iconTint = ExpenseSemanticColors.Reports,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
