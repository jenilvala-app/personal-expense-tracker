package com.jenil.expensetracker.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons

/** Screen 8: Settings — account, backup, categories, reminder, export, delete data. */
@Composable
fun SettingsScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onOpenCategories: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            TabLargeTitle(
                title = "Settings",
                scrollOffset = scrollOffset,
            )
        }
        item { IrisSectionHeader("Account & Backup", topPadding = 0.dp) }
        item {
            IrisGroupedList(
                modifier = Modifier.padding(horizontal = 16.dp),
                dividerStart = 56.dp,
            ) {
                item {
                    IrisListItem(
                        headline = "Account",
                        supporting = "Google login or Guest (Phase 5)",
                        leading = { IrisListIcon(IrisIcons.Person, ExpenseSemanticColors.Total) },
                    )
                }
                item {
                    IrisListItem(
                        headline = "Google Drive backup",
                        supporting = "Hidden app data backup (Phase 6)",
                        leading = { IrisListIcon(ExpenseIcons.Cloud, ExpenseSemanticColors.Backup) },
                    )
                }
            }
        }
        item { IrisSectionHeader("App") }
        item {
            IrisGroupedList(
                modifier = Modifier.padding(horizontal = 16.dp),
                dividerStart = 56.dp,
            ) {
                item {
                    IrisListItem(
                        headline = "Categories",
                        leading = { IrisListIcon(IrisIcons.Grid, ExpenseSemanticColors.Categories) },
                        showChevron = true,
                        onClick = onOpenCategories,
                    )
                }
                item {
                    IrisListItem(
                        headline = "Daily reminder",
                        supporting = "Default 9:00 PM (Phase 7)",
                        leading = { IrisListIcon(IrisIcons.Bell, ExpenseSemanticColors.Reminder) },
                    )
                }
                item {
                    IrisListItem(
                        headline = "Export CSV",
                        supporting = "Phase 7",
                        leading = { IrisListIcon(ExpenseIcons.Export, ExpenseSemanticColors.Export) },
                    )
                }
                item {
                    IrisListItem(
                        headline = "App lock",
                        supporting = "Fingerprint or phone PIN (Phase 7)",
                        leading = { IrisListIcon(ExpenseIcons.Lock, ExpenseSemanticColors.Security) },
                    )
                }
            }
        }
        item { IrisSectionHeader("Data") }
        item {
            IrisGroupedList(
                modifier = Modifier.padding(horizontal = 16.dp),
                dividerStart = 56.dp,
            ) {
                item {
                    IrisListItem(
                        headline = "Delete all data",
                        supporting = "Removes data from phone and Drive (Phase 7)",
                        leading = { IrisListIcon(IrisIcons.Trash, ExpenseSemanticColors.Destructive) },
                    )
                }
            }
        }
    }
}
