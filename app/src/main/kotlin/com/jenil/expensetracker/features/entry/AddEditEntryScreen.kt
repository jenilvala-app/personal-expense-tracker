package com.jenil.expensetracker.features.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.PlaceholderCard
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset

/** Screen 4: Add / Edit entry — fast manual entry form (wired in Phase 3). */
@Composable
fun AddEditEntryScreen(
    isEditing: Boolean,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    IrisLargeTitleScaffold(
        title = if (isEditing) "Edit entry" else "Add entry",
        subtitle = "Fast manual entry (Phase 3)",
        scrollOffset = listState.titleScrollOffset(),
        navigationIcon = { IrisBackButton(onClick = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LargeTitle() }
            item {
                PlaceholderCard(
                    title = "Amount & type",
                    subtitle = "Spend, Money In, or Transfer",
                    icon = ExpenseIcons.Rupee,
                    iconTint = ExpenseSemanticColors.Spend,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item { IrisSectionHeader("Details") }
            item {
                IrisGroupedList(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    dividerStart = 56.dp,
                ) {
                    item {
                        IrisListItem(
                            headline = "Account",
                            value = "UPI / Cash",
                            leading = { IrisListIcon(ExpenseIcons.Wallet, ExpenseSemanticColors.Upi) },
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Category",
                            value = "Tap buttons",
                            leading = { IrisListIcon(IrisIcons.Grid, ExpenseSemanticColors.Categories) },
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Date & time",
                            value = "Now",
                            leading = { IrisListIcon(ExpenseIcons.Calendar, ExpenseSemanticColors.Total) },
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Note",
                            value = "Optional",
                            leading = { IrisListIcon(IrisIcons.Tune, ExpenseSemanticColors.Reports) },
                        )
                    }
                }
            }
        }
    }
}
