package com.jenil.expensetracker.features.bills

import android.app.DatePickerDialog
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.RecurringBill
import com.jenil.expensetracker.domain.RecurringBillRules
import com.jenil.expensetracker.domain.ReportsLogic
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
import dev.irisui.content.IrisIconTile
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.IrisHaptic
import dev.irisui.effects.irisClickable
import dev.irisui.inputs.IrisTextField
import dev.irisui.inputs.IrisUnderlineTextField
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisChip
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.titleScrollOffset
import dev.irisui.popups.IrisDialog
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val billDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun formatEditablePaise(paise: Long): String {
    if (paise <= 0L) return ""
    val r = paise / 100L
    val p = paise % 100L
    return if (p == 0L) r.toString() else "$r.${p.toString().padStart(2, '0')}"
}

/** Pending payment state for the frosted-glass "Enter actual bill amount" dialog. */
private data class PendingBillPayment(
    val bill: RecurringBill,
    val amountRaw: String,
    val account: AccountType,
    val updateUsualAmount: Boolean,
    val error: String? = null,
)

/**
 * Manages recurring / fixed bills (e.g., Electricity bill every 2 months with a different amount
 * each time, or Rent/Wi-Fi every month). Paying prompts for the actual bill amount, logs a real
 * Spend entry, and advances the next due date automatically.
 */
@Composable
fun FixedBillsScreen(
    bills: List<RecurringBill>,
    allCategories: List<Category>,
    onBack: () -> Unit,
    onAddBill: () -> Unit,
    onEditBill: (String) -> Unit,
    onMarkPaid: (
        id: String,
        actualAmountRaw: String,
        accountOverride: AccountType,
        updateUsualAmount: Boolean,
        allowNegative: Boolean,
    ) -> SaveEntryResult,
) {
    val colors = IrisTheme.colors
    val listState = rememberLazyListState()
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }
    val categoryNames = remember(allCategories) { allCategories.associate { it.id to it.name } }
    val summary = remember(bills, allCategories, today) {
        ReportsLogic.buildFixedBillsSummary(bills, allCategories, today)
    }

    val dueBills = remember(bills, today) {
        bills.filter { RecurringBillRules.isDueOrOverdue(it, today) }
    }
    var payDialog by remember { mutableStateOf<PendingBillPayment?>(null) }
    var negativeWarning by remember { mutableStateOf<Pair<PendingBillPayment, SaveEntryResult.ConfirmNegative>?>(null) }
    var paidFeedback by remember { mutableStateOf<String?>(null) }

    fun openPayDialog(bill: RecurringBill) {
        payDialog = PendingBillPayment(
            bill = bill,
            amountRaw = formatEditablePaise(bill.amountPaise),
            account = bill.account,
            updateUsualAmount = true,
        )
    }

    fun submitPayment(payment: PendingBillPayment, allowNegative: Boolean = false) {
        val result = onMarkPaid(
            payment.bill.id,
            payment.amountRaw,
            payment.account,
            payment.updateUsualAmount,
            allowNegative,
        )
        when (result) {
            is SaveEntryResult.Saved -> {
                payDialog = null
                negativeWarning = null
                paidFeedback = "Marked \"${payment.bill.name}\" paid (${MoneyRules.formatInr(result.entry.amountPaise)}). Next due updated."
            }
            is SaveEntryResult.ConfirmNegative -> {
                payDialog = null
                negativeWarning = payment to result
            }
            is SaveEntryResult.Error -> {
                payDialog = payment.copy(error = result.message)
            }
        }
    }

    IrisLargeTitleScaffold(
        title = "Fixed bills",
        subtitle = "Same schedule, fixed or changing amount",
        scrollOffset = listState.titleScrollOffset(),
        navigationIcon = { IrisBackButton(onClick = onBack) },
        actions = {
            IrisIconButton(
                icon = IrisIcons.Plus,
                onClick = onAddBill,
                contentDescription = "Add fixed bill",
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LargeTitle() }

            item {
                IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    IrisText(
                        "Estimated / last monthly total",
                        style = IrisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    IrisText(
                        if (summary.monthlyEquivalentPaise == 0L && summary.totalActiveBills > 0) {
                            "Variable"
                        } else {
                            "~${MoneyRules.formatInr(summary.monthlyEquivalentPaise)} / mo"
                        },
                        style = IrisTheme.typography.numeric.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    val statusText = buildString {
                        append("${summary.totalActiveBills} active")
                        if (summary.dueNowCount > 0) append(" · ${summary.dueNowCount} due now")
                        else if (summary.upcomingCount > 0) append(" · ${summary.upcomingCount} due in 7d")
                    }
                    IrisText(
                        statusText,
                        style = IrisTheme.typography.bodySmall,
                        color = if (summary.dueNowCount > 0) colors.destructive else colors.contentSecondary,
                    )
                }
            }

            if (!paidFeedback.isNullOrBlank()) {
                item {
                    IrisText(
                        text = paidFeedback!!,
                        style = IrisTheme.typography.caption,
                        color = ExpenseSemanticColors.Income,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            if (bills.isEmpty()) {
                item {
                    IrisCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        onClick = onAddBill,
                    ) {
                        IrisText("No fixed bills yet", style = IrisTheme.typography.headline)
                        Spacer(Modifier.height(4.dp))
                        IrisText(
                            "Add repeating bills like Electricity (changes every 2 months), Grocery, Wi-Fi, or Rent. Each time you mark paid, you enter the exact bill amount.",
                            style = IrisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                        )
                    }
                }
            } else {
                if (dueBills.isNotEmpty()) {
                    item { IrisSectionHeader("Due now", topPadding = 8.dp) }
                    item {
                        IrisGroupedList(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            dividerStart = 68.dp,
                        ) {
                            for (bill in dueBills) {
                                item {
                                    RecurringBillRow(
                                        bill = bill,
                                        categoryName = categoryNames[bill.categoryId] ?: "Other",
                                        today = today,
                                        showMarkPaid = true,
                                        onClick = { onEditBill(bill.id) },
                                        onMarkPaid = { openPayDialog(bill) },
                                    )
                                }
                            }
                        }
                    }
                }

                item { IrisSectionHeader("All fixed bills", topPadding = 8.dp) }
                item {
                    IrisGroupedList(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        dividerStart = 68.dp,
                    ) {
                        for (bill in bills) {
                            item {
                                RecurringBillRow(
                                    bill = bill,
                                    categoryName = categoryNames[bill.categoryId] ?: "Other",
                                    today = today,
                                    showMarkPaid = false,
                                    onClick = { onEditBill(bill.id) },
                                    onMarkPaid = { openPayDialog(bill) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                IrisText(
                    "If a bill changes every cycle (like Electricity based on units), leave Amount blank or enter your last bill. Tapping Mark paid always asks for this cycle's exact amount before recording the Spend entry.",
                    style = IrisTheme.typography.caption,
                    color = colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }
    }

    PayBillDialog(
        payment = payDialog,
        onChange = { payDialog = it },
        onDismiss = { payDialog = null },
        onConfirm = { submitPayment(it, allowNegative = false) },
    )

    val warning = negativeWarning
    IrisDialog(
        visible = warning != null,
        onDismissRequest = { negativeWarning = null },
        title = "Balance will go below zero",
        message = warning?.let { (payment, res) ->
            "Paying \"${payment.bill.name}\" will bring your ${TransactionVisuals.accountLabel(res.account)} balance to ${MoneyRules.formatInr(res.resultingBalancePaise)}. Record anyway?"
        },
        confirmText = "Record anyway",
        dismissText = "Cancel",
        onConfirm = {
            warning?.let { (payment, _) -> submitPayment(payment, allowNegative = true) }
        },
    )
}

@Composable
private fun PayBillDialog(
    payment: PendingBillPayment?,
    onChange: (PendingBillPayment) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (PendingBillPayment) -> Unit,
) {
    val colors = IrisTheme.colors
    val focus = remember { FocusRequester() }
    IrisDialog(
        visible = payment != null,
        onDismissRequest = onDismiss,
        title = payment?.let { "Pay ${it.bill.name}" } ?: "Pay bill",
        message = payment?.error ?: "Enter the exact amount for this cycle (for example: 2120).",
        confirmText = "Mark paid",
        dismissText = "Cancel",
        confirmEnabled = payment != null && (MoneyRules.parseRupeesToPaise(payment.amountRaw) ?: 0L) > 0L,
        onConfirm = { payment?.let(onConfirm) },
        content = {
            if (payment != null) {
                LaunchedEffect(payment.bill.id) {
                    runCatching { focus.requestFocus() }
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IrisUnderlineTextField(
                        value = payment.amountRaw,
                        onValueChange = {
                            onChange(payment.copy(amountRaw = sanitizeMoneyInput(it), error = null))
                        },
                        placeholder = "₹ Amount paid",
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        focusRequester = focus,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccountType.entries.forEach { option ->
                            IrisChip(
                                text = TransactionVisuals.accountLabel(option),
                                selected = payment.account == option,
                                onClick = { onChange(payment.copy(account = option)) },
                            )
                        }
                    }
                    IrisChip(
                        text = if (payment.updateUsualAmount) "Save as usual/last amount ✓" else "Keep old estimate",
                        selected = payment.updateUsualAmount,
                        onClick = { onChange(payment.copy(updateUsualAmount = !payment.updateUsualAmount)) },
                    )
                    IrisText(
                        "Need to attach a bill photo? Tap this entry in History after saving.",
                        style = IrisTheme.typography.caption,
                        color = colors.contentSecondary,
                    )
                }
            }
        },
    )
}

@Composable
private fun RecurringBillRow(
    bill: RecurringBill,
    categoryName: String,
    today: LocalDate,
    showMarkPaid: Boolean,
    onClick: () -> Unit,
    onMarkPaid: () -> Unit,
) {
    val colors = IrisTheme.colors
    val dueLabel = RecurringBillRules.dueStatusLabel(bill, today)
    val isDue = RecurringBillRules.isDueOrOverdue(bill, today)
    val monthlyEq = RecurringBillRules.monthlyEquivalentPaise(bill)
    val supporting = buildString {
        append(RecurringBillRules.frequencyLabel(bill.repeatMonths))
        append(" · ")
        append(categoryName)
        append(" · ")
        append(dueLabel)
        if (bill.amountPaise > 0L && bill.repeatMonths > 1) {
            append(" (~${MoneyRules.formatInr(monthlyEq)}/mo)")
        }
    }

    IrisListItem(
        headline = bill.name,
        supporting = supporting,
        leading = {
            IrisIconTile(
                icon = ExpenseIcons.Calendar,
                color = TransactionVisuals.categoryColor(bill.categoryId),
                size = 36.dp,
            )
        },
        trailing = {
            if (showMarkPaid) {
                Box(
                    Modifier
                        .clip(IrisTheme.shapes.pill)
                        .background(colors.accent)
                        .irisClickable(onClick = onMarkPaid, haptic = IrisHaptic.Tap)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    IrisText(
                        "Mark paid",
                        style = IrisTheme.typography.chip,
                        color = colors.onAccent,
                    )
                }
            } else {
                IrisText(
                    if (bill.amountPaise > 0L) MoneyRules.formatInr(bill.amountPaise) else "Variable",
                    style = IrisTheme.typography.label.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = when {
                        isDue -> colors.destructive
                        bill.amountPaise == 0L -> colors.contentSecondary
                        else -> colors.content
                    },
                )
            }
        },
        showChevron = !showMarkPaid,
        onClick = onClick,
    )
}

/** Form screen to add or edit a recurring fixed bill (fixed or variable amount per cycle). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditFixedBillScreen(
    existingBill: RecurringBill?,
    defaultAccount: AccountType,
    categories: List<Category>,
    onBack: () -> Unit,
    onSave: (
        editingId: String?,
        name: String,
        amountRaw: String,
        account: AccountType,
        categoryId: String?,
        repeatMonths: Int,
        nextDueEpochDay: Long,
        note: String,
    ) -> String?,
    onDelete: (String) -> Unit,
    onMarkPaid: (
        id: String,
        actualAmountRaw: String,
        accountOverride: AccountType,
        updateUsualAmount: Boolean,
        allowNegative: Boolean,
    ) -> SaveEntryResult,
) {
    val colors = IrisTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val nameFocus = remember { FocusRequester() }
    val isEditing = existingBill != null
    val today = remember { LocalDate.now(ZoneId.systemDefault()) }

    var name by remember(existingBill?.id) { mutableStateOf(existingBill?.name.orEmpty()) }
    var amountRaw by remember(existingBill?.id) {
        mutableStateOf(existingBill?.let { formatEditablePaise(it.amountPaise) } ?: "")
    }
    var account by remember(existingBill?.id) {
        mutableStateOf(existingBill?.account ?: defaultAccount)
    }
    var selectedCategoryId by remember(existingBill?.id) {
        mutableStateOf(
            existingBill?.categoryId
                ?: categories.firstOrNull { it.id == "cat_recharge_bills" }?.id
                ?: categories.firstOrNull()?.id,
        )
    }
    var repeatMonths by remember(existingBill?.id) {
        mutableIntStateOf(existingBill?.repeatMonths ?: 1)
    }
    var nextDueEpochDay by remember(existingBill?.id) {
        mutableLongStateOf(existingBill?.nextDueEpochDay ?: today.toEpochDay())
    }
    var note by remember(existingBill?.id) { mutableStateOf(existingBill?.note.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var payDialog by remember { mutableStateOf<PendingBillPayment?>(null) }
    var negativeWarning by remember { mutableStateOf<Pair<PendingBillPayment, SaveEntryResult.ConfirmNegative>?>(null) }

    LaunchedEffect(existingBill?.id) {
        if (!isEditing) runCatching { nameFocus.requestFocus() }
    }

    fun openDatePicker() {
        val current = LocalDate.ofEpochDay(nextDueEpochDay)
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                nextDueEpochDay = LocalDate.of(year, monthZeroBased + 1, dayOfMonth).toEpochDay()
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }

    fun attemptSave() {
        focusManager.clearFocus()
        val err = onSave(
            existingBill?.id,
            name,
            amountRaw,
            account,
            selectedCategoryId,
            repeatMonths,
            nextDueEpochDay,
            note,
        )
        if (err == null) {
            errorMessage = null
            onBack()
        } else {
            errorMessage = err
        }
    }

    fun submitPayment(payment: PendingBillPayment, allowNegative: Boolean = false) {
        val result = onMarkPaid(
            payment.bill.id,
            payment.amountRaw,
            payment.account,
            payment.updateUsualAmount,
            allowNegative,
        )
        when (result) {
            is SaveEntryResult.Saved -> {
                payDialog = null
                negativeWarning = null
                onBack()
            }
            is SaveEntryResult.ConfirmNegative -> {
                payDialog = null
                negativeWarning = payment to result
            }
            is SaveEntryResult.Error -> {
                payDialog = payment.copy(error = result.message)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        IrisLargeTitleScaffold(
            title = if (isEditing) "Edit fixed bill" else "Add fixed bill",
            scrollOffset = listState.titleScrollOffset(),
            navigationIcon = { IrisBackButton(onClick = onBack) },
            actions = {
                if (isEditing) {
                    IrisIconButton(
                        icon = IrisIcons.Trash,
                        onClick = { showDeleteConfirm = true },
                        contentDescription = "Delete fixed bill",
                        tint = colors.destructive,
                    )
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().imePadding()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = padding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { LargeTitle() }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisTextField(
                                value = name,
                                onValueChange = {
                                    name = it
                                    errorMessage = null
                                },
                                label = "Bill name",
                                placeholder = "For example: Electricity bill",
                                modifier = Modifier.focusRequester(nameFocus),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            )
                            Spacer(Modifier.height(14.dp))
                            IrisText(
                                "Usual / last amount (optional)",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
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
                                    modifier = Modifier.weight(1f),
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
                                                    "Varies",
                                                    style = IrisTheme.typography.numeric.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = colors.contentTertiary,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            IrisText(
                                "Leave blank if the amount changes every cycle (like Electricity). You can enter the exact amount when marking paid.",
                                style = IrisTheme.typography.caption,
                                color = colors.contentSecondary,
                            )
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
                                "Repeats",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (months in RecurringBillRules.PRESET_INTERVALS_MONTHS) {
                                    IrisChip(
                                        text = RecurringBillRules.shortFrequencyLabel(months),
                                        selected = repeatMonths == months,
                                        onClick = { repeatMonths = months },
                                    )
                                }
                            }
                            val parsed = MoneyRules.parseRupeesToPaise(amountRaw)
                            if (parsed != null && parsed > 0L && repeatMonths > 1) {
                                val monthlyEq = (parsed + repeatMonths / 2L) / repeatMonths.toLong()
                                Spacer(Modifier.height(8.dp))
                                IrisText(
                                    "${RecurringBillRules.frequencyLabel(repeatMonths)} · est. ${MoneyRules.formatInr(monthlyEq)}/mo in Reports",
                                    style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                    color = colors.contentSecondary,
                                )
                            }
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisText(
                                "Account",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AccountType.entries.forEach { option ->
                                    IrisChip(
                                        text = TransactionVisuals.accountLabel(option),
                                        selected = account == option,
                                        onClick = { account = option },
                                    )
                                }
                            }
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisText(
                                "Category",
                                style = IrisTheme.typography.sectionHeader,
                                color = colors.contentSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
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

                    item {
                        IrisGroupedList(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            dividerStart = 56.dp,
                        ) {
                            item {
                                IrisListItem(
                                    headline = "Next due date",
                                    value = LocalDate.ofEpochDay(nextDueEpochDay).format(billDateFmt),
                                    leading = { IrisListIcon(ExpenseIcons.Calendar, ExpenseSemanticColors.Total) },
                                    showChevron = true,
                                    onClick = ::openDatePicker,
                                )
                            }
                        }
                    }

                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            IrisTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = "Note (optional)",
                                placeholder = "For example: Meter #1234",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            )
                        }
                    }

                    if (existingBill != null) {
                        item {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                IrisSecondaryButton(
                                    text = "Mark paid now",
                                    onClick = {
                                        focusManager.clearFocus()
                                        payDialog = PendingBillPayment(
                                            bill = existingBill,
                                            amountRaw = amountRaw,
                                            account = account,
                                            updateUsualAmount = true,
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(8.dp)) }
                }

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
                        text = if (isEditing) "Save changes" else "Save bill",
                        onClick = ::attemptSave,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        PayBillDialog(
            payment = payDialog,
            onChange = { payDialog = it },
            onDismiss = { payDialog = null },
            onConfirm = { submitPayment(it, allowNegative = false) },
        )

        val warning = negativeWarning
        IrisDialog(
            visible = warning != null,
            onDismissRequest = { negativeWarning = null },
            title = "Balance will go below zero",
            message = warning?.let { (payment, res) ->
                "Paying \"${payment.bill.name}\" will bring your ${TransactionVisuals.accountLabel(res.account)} balance to ${MoneyRules.formatInr(res.resultingBalancePaise)}. Record anyway?"
            },
            confirmText = "Record anyway",
            dismissText = "Cancel",
            onConfirm = {
                warning?.let { (payment, _) -> submitPayment(payment, allowNegative = true) }
            },
        )

        IrisDialog(
            visible = showDeleteConfirm,
            onDismissRequest = { showDeleteConfirm = false },
            title = "Delete fixed bill?",
            message = "Past paid entries stay in History; only future reminders for this bill will be removed.",
            confirmText = "Delete",
            dismissText = "Cancel",
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                existingBill?.let {
                    onDelete(it.id)
                    onBack()
                }
            },
        )
    }
}
