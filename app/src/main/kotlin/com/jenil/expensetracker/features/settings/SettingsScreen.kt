package com.jenil.expensetracker.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AuthState
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.ui.components.ExpenseDialog
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme

/** Screen 8: Settings — account, backup, categories, reminder, export, delete data. */
@Composable
fun SettingsScreen(
    authState: AuthState,
    isAuthBusy: Boolean,
    authError: String?,
    isSyncing: Boolean,
    lastBackupAtMillis: Long?,
    lastBackupError: String?,
    hasUnsyncedChanges: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onLoginWithGoogle: () -> Unit,
    onBackupNow: () -> Unit,
    onLogout: () -> Unit,
    onOpenCategories: () -> Unit,
) {
    val colors = IrisTheme.colors
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val backupStatusText = when {
        isSyncing -> "Backing up..."
        lastBackupAtMillis != null -> {
            val base = "Last backup: ${DateFormatting.formatEntryTimestamp(lastBackupAtMillis)}"
            if (hasUnsyncedChanges) "$base · pending changes" else base
        }
        else -> "Not backed up yet"
    }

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
                if (authState.isGoogleSignedIn) {
                    item {
                        IrisListItem(
                            headline = authState.email.orEmpty(),
                            supporting = "Google Drive backup active",
                            leading = { IrisListIcon(IrisIcons.Person, ExpenseSemanticColors.Income) },
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Back up now",
                            supporting = backupStatusText,
                            leading = { IrisListIcon(ExpenseIcons.Cloud, ExpenseSemanticColors.Backup) },
                            showChevron = !isSyncing,
                            enabled = !isSyncing && !isAuthBusy,
                            onClick = onBackupNow,
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Log out",
                            supporting = "Clears local data on this phone",
                            leading = { IrisListIcon(IrisIcons.Back, ExpenseSemanticColors.Warning) },
                            onClick = { showLogoutConfirm = true },
                        )
                    }
                } else {
                    item {
                        IrisListItem(
                            headline = "Guest: not backed up",
                            supporting = "Data is stored only on this phone",
                            leading = { IrisListIcon(IrisIcons.Person, ExpenseSemanticColors.Warning) },
                        )
                    }
                    item {
                        IrisListItem(
                            headline = if (isAuthBusy) "Signing in..." else "Login with Google",
                            supporting = "Keep all your existing entries and enable Drive backup",
                            leading = { IrisListIcon(ExpenseIcons.Cloud, ExpenseSemanticColors.Total) },
                            showChevron = !isAuthBusy,
                            enabled = !isAuthBusy,
                            onClick = onLoginWithGoogle,
                        )
                    }
                }
            }
        }
        if (!authError.isNullOrBlank()) {
            item {
                IrisText(
                    text = authError,
                    style = IrisTheme.typography.caption,
                    color = colors.destructive,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                )
            }
        }
        if (authState.isGoogleSignedIn && !lastBackupError.isNullOrBlank()) {
            item {
                IrisText(
                    text = lastBackupError,
                    style = IrisTheme.typography.caption,
                    color = colors.destructive,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                )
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

    ExpenseDialog(
        visible = showLogoutConfirm,
        onDismissRequest = { showLogoutConfirm = false },
        title = if (hasUnsyncedChanges) "Unsynced changes!" else "Log out?",
        message = if (hasUnsyncedChanges) {
            "Some recent changes have not been backed up to Google Drive yet. Logging out will clear all local data from this phone, so those unsynced changes will be lost."
        } else {
            "Logging out will clear local data from this phone so another account does not get it. Your backup remains safe in Google Drive."
        },
        confirmText = if (hasUnsyncedChanges) "Log out anyway" else "Log out",
        dismissText = "Cancel",
        destructive = hasUnsyncedChanges,
        onConfirm = {
            showLogoutConfirm = false
            onLogout()
        },
    )
}
