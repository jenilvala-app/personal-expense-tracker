package com.jenil.expensetracker.features.welcome

import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.R
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.IrisGlassActionDialog
import dev.irisui.buttons.IrisSecondaryButton
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.navigation.IrisScaffold

/** Screen 1: Welcome — choose Google login or Guest (with frosted glass Iris warning dialog). */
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
                            .size(64.dp)
                            .clip(IrisTheme.shapes.field),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_background),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = "Personal Expense Tracker icon",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.44f
                                    scaleY = 1.44f
                                },
                        )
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
                    IrisSecondaryButton(
                        text = "Use as Guest",
                        onClick = { showGuestWarning = true },
                        enabled = !isAuthBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Authentic frosted-glass Iris dialog with exact warning text from Section 7 (Phase 5).
        IrisGlassActionDialog(
            visible = showGuestWarning,
            onDismissRequest = { showGuestWarning = false },
            title = "Use as Guest?",
            confirmText = "OK, use as Guest",
            dismissText = "Login with Google",
            onConfirm = {
                showGuestWarning = false
                onConfirmGuest()
            },
            onDismissButtonClick = {
                showGuestWarning = false
                onContinueWithGoogle()
            },
        ) {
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
        }
    }
}
