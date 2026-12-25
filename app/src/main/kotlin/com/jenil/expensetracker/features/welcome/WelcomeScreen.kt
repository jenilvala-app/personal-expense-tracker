package com.jenil.expensetracker.features.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.ExpenseSecondaryButton
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.navigation.IrisScaffold

/** Screen 1: Welcome — choose Google login or Guest (wired in Phase 5). */
@Composable
fun WelcomeScreen(
    onContinueWithGoogle: () -> Unit,
    onUseAsGuest: () -> Unit,
) {
    val colors = IrisTheme.colors
    IrisScaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(top = 48.dp)) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(IrisTheme.shapes.field)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    IrisIcon(ExpenseIcons.Rupee, null, tint = colors.onAccent, size = 28.dp)
                }
                Spacer(Modifier.height(24.dp))
                IrisText("Personal Expense\nTracker", style = IrisTheme.typography.largeTitle)
                Spacer(Modifier.height(10.dp))
                IrisText(
                    "Track your UPI and Cash spending manually, offline-first.",
                    style = IrisTheme.typography.subtitle,
                    color = colors.contentSecondary,
                )
            }

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpensePrimaryButton(
                    text = "Continue with Google",
                    onClick = onContinueWithGoogle,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExpenseSecondaryButton(
                    text = "Use as Guest",
                    onClick = onUseAsGuest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
