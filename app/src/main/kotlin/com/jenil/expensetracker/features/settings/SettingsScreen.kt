package com.jenil.expensetracker.features.settings

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AuthState
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.ui.components.TabLargeTitle
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.inputs.IrisSwitch
import dev.irisui.popups.IrisDialog
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeDisplayFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dateDisplayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Screen 8: Settings — account, backup, categories, reminder, CSV export, app lock, delete all data. */
@Composable
fun SettingsScreen(
    authState: AuthState,
    isAuthBusy: Boolean,
    authError: String?,
    isSyncing: Boolean,
    lastBackupAtMillis: Long?,
    lastBackupError: String?,
    hasUnsyncedChanges: Boolean,
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    appLockEnabled: Boolean,
    settingsMessage: String?,
    isDeletingAll: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    scrollOffset: () -> Float,
    onLoginWithGoogle: () -> Unit,
    onBackupNow: () -> Unit,
    onLogout: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenFixedBills: () -> Unit = {},
    onToggleReminder: (Boolean) -> Unit,
    onChangeReminderTime: (hour: Int, minute: Int) -> Unit,
    onExportCsv: (startDate: LocalDate, endDate: LocalDate) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onConfirmDeleteAllData: () -> Unit,
) {
    val colors = IrisTheme.colors
    val context = LocalContext.current
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }

    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportStart by remember { mutableStateOf(today.withDayOfMonth(1)) }
    var exportEnd by remember { mutableStateOf(today) }

    var showDeleteStep1 by remember { mutableStateOf(false) }
    var showDeleteStep2 by remember { mutableStateOf(false) }

    val backupStatusText = when {
        isSyncing -> "Backing up..."
        lastBackupAtMillis != null -> {
            val base = "Last backup: ${DateFormatting.formatEntryTimestamp(lastBackupAtMillis)}"
            if (hasUnsyncedChanges) "$base · pending changes" else base
        }
        else -> "Not backed up yet"
    }

    val reminderTimeText = LocalTime.of(reminderHour, reminderMinute).format(timeDisplayFmt)

    fun openTimePicker() {
        TimePickerDialog(
            context,
            { _, hourOfDay, minute -> onChangeReminderTime(hourOfDay, minute) },
            reminderHour,
            reminderMinute,
            false,
        ).show()
    }

    fun pickDate(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                onPicked(LocalDate.of(year, monthZeroBased + 1, dayOfMonth))
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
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
                            enabled = !isSyncing && !isAuthBusy && !isDeletingAll,
                            onClick = onBackupNow,
                        )
                    }
                    item {
                        IrisListItem(
                            headline = "Log out",
                            supporting = "Clears local data on this phone",
                            leading = { IrisListIcon(IrisIcons.Back, ExpenseSemanticColors.Warning) },
                            enabled = !isDeletingAll,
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
                            enabled = !isAuthBusy && !isDeletingAll,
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
                        headline = "Fixed bills",
                        supporting = "Repeating bills every month or 2 months",
                        leading = { IrisListIcon(ExpenseIcons.Calendar, ExpenseSemanticColors.Reports) },
                        showChevron = true,
                        onClick = onOpenFixedBills,
                    )
                }
                item {
                    IrisListItem(
                        headline = "Daily reminder",
                        supporting = "Did you write today's spending?",
                        leading = { IrisListIcon(IrisIcons.Bell, ExpenseSemanticColors.Reminder) },
                        trailing = {
                            IrisSwitch(
                                checked = reminderEnabled,
                                onCheckedChange = onToggleReminder,
                            )
                        },
                    )
                }
                if (reminderEnabled) {
                    item {
                        IrisListItem(
                            headline = "Reminder time",
                            value = reminderTimeText,
                            leading = { IrisListIcon(ExpenseIcons.History, ExpenseSemanticColors.Reminder) },
                            showChevron = true,
                            onClick = ::openTimePicker,
                        )
                    }
                }
                item {
                    IrisListItem(
                        headline = "Export CSV",
                        supporting = "Share entries for any date range",
                        leading = { IrisListIcon(ExpenseIcons.Export, ExpenseSemanticColors.Export) },
                        showChevron = true,
                        onClick = { showExportDialog = true },
                    )
                }
                item {
                    IrisListItem(
                        headline = "App lock",
                        supporting = "Fingerprint or phone PIN",
                        leading = { IrisListIcon(ExpenseIcons.Lock, ExpenseSemanticColors.Security) },
                        trailing = {
                            IrisSwitch(
                                checked = appLockEnabled,
                                onCheckedChange = onToggleAppLock,
                            )
                        },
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
                        headline = if (isDeletingAll) "Deleting data..." else "Delete all data",
                        supporting = if (authState.isGoogleSignedIn) {
                            "Removes data from phone and Google Drive"
                        } else {
                            "Removes all local data from this phone"
                        },
                        leading = { IrisListIcon(IrisIcons.Trash, ExpenseSemanticColors.Destructive) },
                        enabled = !isDeletingAll,
                        onClick = { showDeleteStep1 = true },
                    )
                }
            }
        }
        if (!settingsMessage.isNullOrBlank()) {
            item {
                IrisText(
                    text = settingsMessage,
                    style = IrisTheme.typography.caption,
                    color = colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp),
                )
            }
        }
    }

    IrisDialog(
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

    IrisDialog(
        visible = showExportDialog,
        onDismissRequest = { showExportDialog = false },
        title = "Export CSV",
        message = "Choose the date range to export and open in a spreadsheet.",
        confirmText = "Export",
        dismissText = "Cancel",
        onConfirm = {
            showExportDialog = false
            onExportCsv(exportStart, exportEnd)
        },
        content = {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IrisCard(
                    modifier = Modifier.weight(1f),
                    color = colors.surfaceElevated,
                    onClick = {
                        pickDate(exportStart) { chosen ->
                            exportStart = chosen
                            if (exportEnd.isBefore(chosen)) exportEnd = chosen
                        }
                    },
                ) {
                    IrisText("Start", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                    IrisText(exportStart.format(dateDisplayFmt), style = IrisTheme.typography.label)
                }
                IrisCard(
                    modifier = Modifier.weight(1f),
                    color = colors.surfaceElevated,
                    onClick = {
                        pickDate(exportEnd) { chosen ->
                            if (chosen.isBefore(exportStart)) exportStart = chosen
                            exportEnd = chosen
                        }
                    },
                ) {
                    IrisText("End", style = IrisTheme.typography.caption, color = colors.contentSecondary)
                    IrisText(exportEnd.format(dateDisplayFmt), style = IrisTheme.typography.label)
                }
            }
        },
    )

    // Two-step frosted glass confirmation for Delete all data (Section 7, Phase 7).
    IrisDialog(
        visible = showDeleteStep1,
        onDismissRequest = { showDeleteStep1 = false },
        title = "Delete all data?",
        message = if (authState.isGoogleSignedIn) {
            "This will permanently delete all entries and categories from this phone AND from your Google Drive backup."
        } else {
            "This will permanently delete all entries and categories saved on this phone."
        },
        confirmText = "Continue",
        dismissText = "Cancel",
        destructive = true,
        onConfirm = {
            showDeleteStep1 = false
            showDeleteStep2 = true
        },
    )

    IrisDialog(
        visible = showDeleteStep2,
        onDismissRequest = { showDeleteStep2 = false },
        title = "Final confirmation",
        message = "This cannot be undone. Are you completely sure you want to delete all your data?",
        confirmText = "Delete everything",
        dismissText = "Cancel",
        destructive = true,
        onConfirm = {
            showDeleteStep2 = false
            onConfirmDeleteAllData()
        },
    )
}
