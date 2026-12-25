package com.jenil.expensetracker.features.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.PlaceholderCard
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisSectionHeader
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset

/** Screen 2: First setup — enter starting money in UPI and Cash (wired in Phase 3). */
@Composable
fun FirstSetupScreen(
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val listState = rememberLazyListState()
    IrisLargeTitleScaffold(
        title = "First setup",
        subtitle = "Enter the money you have right now",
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
            item { IrisSectionHeader("Opening balances", topPadding = 0.dp) }
            item {
                PlaceholderCard(
                    title = "UPI balance",
                    subtitle = "Input added in Phase 3",
                    icon = ExpenseIcons.Wallet,
                    iconTint = ExpenseSemanticColors.Upi,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                PlaceholderCard(
                    title = "Cash balance",
                    subtitle = "Input added in Phase 3",
                    icon = ExpenseIcons.Cash,
                    iconTint = ExpenseSemanticColors.Cash,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
                ExpensePrimaryButton(
                    text = "Continue",
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }
    }
}
