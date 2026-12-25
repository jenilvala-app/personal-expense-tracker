package com.jenil.expensetracker.features.entry

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.SaveEntryResult
import com.jenil.expensetracker.features.setup.sanitizeMoneyInput
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import com.jenil.expensetracker.ui.theme.TransactionVisuals
import dev.irisui.buttons.IrisIconButton
import dev.irisui.buttons.IrisSecondaryButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.inputs.IrisTextField
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisChip
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.IrisSegmentedTabs
import dev.irisui.navigation.titleScrollOffset
import dev.irisui.popups.IrisDialog
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

private val EntryTabs = listOf("Spend", "Money In", "Transfer")

/**
 * Screen 4: Add / Edit entry.
 * On Add: number keyboard opens immediately, last used account is pre-selected,
 * categories are one-tap buttons, note is optional, and date/time defaults to now.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditEntryScreen(
    existingEntry: ExpenseTransaction?,
    defaultAccount: AccountType,
    categories: List<Category>,
    onBack: () -> Unit,
    onSave: (
        editingId: String?,
        type: TransactionType,
        amountRaw: String,
        account: AccountType,
        toAccount: AccountType?,
        categoryId: String?,
        note: String,
        dateTimeMillis: Long,
        allowNegative: Boolean,
    ) -> SaveEntryResult,
    onDelete: (String) -> Unit,
) {
    val colors = IrisTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val amountFocusRequester = remember { FocusRequester() }
    val isEditing = existingEntry != null
    val isOpeningEntry = existingEntry?.type == TransactionType.OPENING

    var selectedType by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.type ?: TransactionType.DEBIT)
    }
    var amountRaw by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.let { formatEditableAmount(it.amountPaise) } ?: "")
    }
    var account by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.account ?: defaultAccount)
    }
    var toAccount by remember(existingEntry?.id) {
        mutableStateOf(
            existingEntry?.toAccount ?: if ((existingEntry?.account ?: defaultAccount) == AccountType.UPI) {
                AccountType.CASH
            } else {
                AccountType.UPI
            },
        )
    }
    var selectedCategoryId by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.categoryId)
    }
    var note by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.note.orEmpty())
    }
    var dateTimeMillis by remember(existingEntry?.id) {
        mutableLongStateOf(existingEntry?.dateTimeMillis ?: System.currentTimeMillis())
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var negativeWarning by remember { mutableStateOf<SaveEntryResult.ConfirmNegative?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(existingEntry?.id) {
        if (!isEditing) {
            amountFocusRequester.requestFocus()
        }
    }

    fun attemptSave(allowNegative: Boolean = false) {
        focusManager.clearFocus()
        val result = onSave(
            existingEntry?.id,
            selectedType,
            amountRaw,
            account,
            if (selectedType == TransactionType.TRANSFER) toAccount else null,
            if (selectedType == TransactionType.DEBIT) selectedCategoryId else null,
            note,
            dateTimeMillis,
            allowNegative,
        )
        when (result) {
            is SaveEntryResult.Saved -> {
                errorMessage = null
                negativeWarning = null
                onBack()
            }
            is SaveEntryResult.Error -> errorMessage = result.message
            is SaveEntryResult.ConfirmNegative -> negativeWarning = result
        }
    }

    fun openDatePicker() {
        val zone = ZoneId.systemDefault()
        val current = Instant.ofEpochMilli(dateTimeMillis).atZone(zone).toLocalDateTime()
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                val updated = LocalDateTime.of(
                    year,
                    monthZeroBased + 1,
                    dayOfMonth,
                    current.hour,
                    current.minute,
                )
                dateTimeMillis = updated.atZone(zone).toInstant().toEpochMilli()
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }

    fun openTimePicker() {
        val zone = ZoneId.systemDefault()
        val current = Instant.ofEpochMilli(dateTimeMillis).atZone(zone).toLocalDateTime()
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                val updated = LocalDateTime.of(
                    current.year,
                    current.monthValue,
                    current.dayOfMonth,
                    hourOfDay,
                    minute,
                )
                dateTimeMillis = updated.atZone(zone).toInstant().toEpochMilli()
            },
            current.hour,
            current.minute,
            false,
        ).show()
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        IrisLargeTitleScaffold(
            title = when {
                isOpeningEntry -> "Edit opening"
                isEditing -> "Edit entry"
                else -> "Add entry"
            },
            scrollOffset = listState.titleScrollOffset(),
            navigationIcon = { IrisBackButton(onClick = onBack) },
            actions = {
                if (existingEntry != null) {
                    IrisIconButton(
                        icon = IrisIcons.Trash,
                        onClick = { showDeleteConfirm = true },
                        contentDescription = "Delete entry",
                        tint = colors.destructive,
                    )
                }
            },
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = padding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { LargeTitle() }

                    if (!isOpeningEntry) {
                        item {
                            val selectedTabIndex = when (selectedType) {
                                TransactionType.DEBIT -> 0
                                TransactionType.CREDIT -> 1
                                TransactionType.TRANSFER -> 2
                                TransactionType.OPENING -> 0
                            }
                            IrisSegmentedTabs(
                                options = EntryTabs,
                                selectedIndex = selectedTabIndex,
                                onSelectedChange = { index ->
                                    selectedType = when (index) {
                                        0 -> TransactionType.DEBIT
                                        1 -> TransactionType.CREDIT
                                        else -> TransactionType.TRANSFER
                                    }
                                    errorMessage = null
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisText(
                                "Amount",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IrisText(
                                    "₹",
                                    style = IrisTheme.typography.numeric.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.contentSecondary,
                                )
                                BasicTextField(
                                    value = amountRaw,
                                    onValueChange = {
                                        amountRaw = sanitizeMoneyInput(it)
                                        errorMessage = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(amountFocusRequester),
                                    singleLine = true,
                                    textStyle = IrisTheme.typography.numeric.copy(
                                        color = colors.content,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    cursorBrush = SolidColor(colors.accent),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                    decorationBox = { inner ->
                                        Box {
                                            if (amountRaw.isEmpty()) {
                                                IrisText(
                                                    "0.00",
                                                    style = IrisTheme.typography.numeric.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    color = colors.contentTertiary,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                )
                            }
                            if (errorMessage != null) {
                                Spacer(Modifier.height(8.dp))
                                IrisText(
                                    errorMessage!!,
                                    style = IrisTheme.typography.bodySmall,
                                    color = colors.destructive,
                                )
                            }
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisText(
                                if (selectedType == TransactionType.TRANSFER) "From → To" else "Account",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AccountType.entries.forEach { option ->
                                    IrisChip(
                                        text = if (selectedType == TransactionType.TRANSFER) {
                                            "From ${TransactionVisuals.accountLabel(option)}"
                                        } else {
                                            TransactionVisuals.accountLabel(option)
                                        },
                                        selected = account == option,
                                        onClick = {
                                            account = option
                                            if (selectedType == TransactionType.TRANSFER) {
                                                toAccount = if (option == AccountType.UPI) AccountType.CASH else AccountType.UPI
                                            }
                                        },
                                    )
                                }
                            }
                            if (selectedType == TransactionType.TRANSFER) {
                                Spacer(Modifier.height(8.dp))
                                IrisText(
                                    "Moving to ${TransactionVisuals.accountLabel(toAccount)} (not counted as spending)",
                                    style = IrisTheme.typography.caption,
                                    color = colors.contentSecondary,
                                )
                            }
                        }
                    }

                    if (selectedType == TransactionType.DEBIT) {
                        item {
                            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                IrisText(
                                    "Category",
                                    style = IrisTheme.typography.sectionHeader,
                                    color = colors.contentSecondary,
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    for (category in categories) {
                                        IrisChip(
                                            text = category.name,
                                            selected = selectedCategoryId == category.id,
                                            onClick = {
                                                selectedCategoryId = category.id
                                                errorMessage = null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = "Note (optional)",
                                placeholder = "For example: tea",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            )
                        }
                    }

                    item { IrisSectionHeader("Date & time", topPadding = 8.dp) }
                    item {
                        IrisGroupedList(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            dividerStart = 56.dp,
                        ) {
                            item {
                                IrisListItem(
                                    headline = "Date",
                                    value = DateFormatting.formatDate(dateTimeMillis),
                                    leading = { IrisListIcon(ExpenseIcons.Calendar, ExpenseSemanticColors.Total) },
                                    showChevron = true,
                                    onClick = ::openDatePicker,
                                )
                            }
                            item {
                                IrisListItem(
                                    headline = "Time",
                                    value = DateFormatting.formatTime(dateTimeMillis),
                                    leading = { IrisListIcon(ExpenseIcons.History, ExpenseSemanticColors.Reports) },
                                    showChevron = true,
                                    onClick = ::openTimePicker,
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(8.dp)) }
                }

                // ColorOS footer pinned above the keyboard: side-by-side Delete + Save in Edit mode.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isEditing) {
                        IrisSecondaryButton(
                            text = "Delete",
                            onClick = { showDeleteConfirm = true },
                            leadingIcon = IrisIcons.Trash,
                            contentColor = colors.destructive,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    ExpensePrimaryButton(
                        text = if (isEditing) "Save changes" else "Save",
                        onClick = { attemptSave(allowNegative = false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val warning = negativeWarning
        IrisDialog(
            visible = warning != null,
            onDismissRequest = { negativeWarning = null },
            title = "Balance will go below zero",
            message = warning?.let {
                "Saving this entry will bring your ${TransactionVisuals.accountLabel(it.account)} balance to ${MoneyRules.formatInr(it.resultingBalancePaise)}. Save anyway?"
            },
            confirmText = "Save anyway",
            dismissText = "Cancel",
            onConfirm = {
                negativeWarning = null
                attemptSave(allowNegative = true)
            },
        )

        IrisDialog(
            visible = showDeleteConfirm,
            onDismissRequest = { showDeleteConfirm = false },
            title = "Delete entry?",
            message = "You can undo this right after from the Home screen.",
            confirmText = "Delete",
            dismissText = "Cancel",
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                existingEntry?.let {
                    onDelete(it.id)
                    onBack()
                }
            },
        )
    }
}

private fun formatEditableAmount(paise: Long): String {
    val rupees = paise / 100L
    val rem = paise % 100L
    return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
}
