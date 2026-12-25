package com.jenil.expensetracker.features.categories

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.PlaceholderCard
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset

/** Screen 7: Categories — add, rename, and delete categories (wired in Phase 2 & Phase 7). */
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    IrisLargeTitleScaffold(
        title = "Categories",
        subtitle = "Default and custom categories",
        scrollOffset = listState.titleScrollOffset(),
        navigationIcon = { IrisBackButton(onClick = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = padding,
        ) {
            item { LargeTitle() }
            item { IrisSectionHeader("Manage categories", topPadding = 0.dp) }
            item {
                PlaceholderCard(
                    title = "No categories loaded yet",
                    subtitle = "Default categories are added in Phase 2; editing in Phase 7.",
                    icon = IrisIcons.Grid,
                    iconTint = ExpenseSemanticColors.Categories,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}
