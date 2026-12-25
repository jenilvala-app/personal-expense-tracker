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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.ui.components.ExpenseDialog
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.ExpenseSecondaryButton
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.navigation.IrisScaffold

/** Screen 1: Welcome — choose Google login or Guest (with data-loss warning dialog). */
@Composable
fun WelcomeScreen(
    isAuthBusy: Boolean,
    authError: String?,
    onContinueWithGoogle: () -> Unit,
    onConfirmGuest: () -> Unit,
) {
    val colors = IrisTheme.colors
    var showGuestWarning by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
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
                    if (!authError.isNullOrBlank()) {
                        IrisText(
                            text = authError,
                            style = IrisTheme.typography.bodySmall,
                            color = colors.destructive,
                        )
                    }
                    ExpensePrimaryButton(
                        text = if (isAuthBusy) "Signing in..." else "Continue with Google",
                        onClick = onContinueWithGoogle,
                        enabled = !isAuthBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ExpenseSecondaryButton(
                        text = "Use as Guest",
                        onClick = { showGuestWarning = true },
                        enabled = !isAuthBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Exact warning copy required by Section 7 (Phase 5) using dim-only modal dialog.
        ExpenseDialog(
            visible = showGuestWarning,
            onDismissRequest = { showGuestWarning = false },
            title = "Use as Guest?",
            confirmText = "OK, use as Guest",
            dismissText = "Login with Google",
            onConfirm = {
                showGuestWarning = false
                onConfirmGuest()
            },
            content = {
                BasicText(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.content)) {
                            append("Warning: ")
                        }
                        append("You are using the app as a Guest. Your data is saved only on this phone. If you delete the app, clear app data, or lose your phone, ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.content)) {
                            append("your data is gone forever.")
                        }
                    },
                    style = IrisTheme.typography.bodySmall.copy(color = colors.contentSecondary),
                )
            },
            // If user taps "Login with Google" instead of dismissing silently:
            onDismissButtonClick = {
                showGuestWarning = false
                onContinueWithGoogle()
            },
        )
    }
}
