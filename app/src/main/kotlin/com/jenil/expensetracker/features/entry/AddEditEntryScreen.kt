package com.jenil.expensetracker.features.entry

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.Category
import com.jenil.expensetracker.domain.DateFormatting
import com.jenil.expensetracker.domain.EntrySuggestions
import com.jenil.expensetracker.domain.ExpenseTransaction
import com.jenil.expensetracker.domain.MoneyRules
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.features.SaveEntryResult
import com.jenil.expensetracker.features.setup.sanitizeMoneyInput
import com.jenil.expensetracker.services.ReceiptPhotoService
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.ReceiptPhotoViewerOverlay
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.ExpenseSemanticColors
import com.jenil.expensetracker.ui.theme.TransactionVisuals
import dev.irisui.buttons.IrisIconButton
import dev.irisui.buttons.IrisSecondaryButton
import dev.irisui.buttons.IrisTextButton
import dev.irisui.content.IrisCard
import dev.irisui.content.IrisGroupedList
import dev.irisui.content.IrisListIcon
import dev.irisui.content.IrisListItem
import dev.irisui.content.IrisSectionHeader
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.core.SmoothRoundedCornerShape
import dev.irisui.effects.buttonRim
import dev.irisui.effects.irisClickable
import dev.irisui.effects.touchGlow
import dev.irisui.effects.touchMotion
import dev.irisui.inputs.IrisLoadingSpinner
import dev.irisui.inputs.IrisTextField
import dev.irisui.navigation.IrisBackButton
import dev.irisui.navigation.IrisChip
import dev.irisui.navigation.IrisChipRow
import dev.irisui.navigation.IrisLargeTitleScaffold
import dev.irisui.navigation.IrisSegmentedTabs
import dev.irisui.navigation.titleScrollOffset
import dev.irisui.popups.IrisDialog
import dev.irisui.popups.IrisInputDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    onSuppressAutoLock: (Boolean) -> Unit = {},
    initialType: TransactionType? = null,
    initialAccount: AccountType? = null,
    transactions: List<ExpenseTransaction> = emptyList(),
    cashBalancePaise: Long = 0L,
    onReconcileCashBalance: ((String) -> SaveEntryResult)? = null,
    onSettleSplit: ((String, AccountType) -> Boolean)? = null,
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
        receiptPhotoName: String?,
        locationName: String?,
        latitude: Double?,
        longitude: Double?,
        splitOwedRaw: String,
    ) -> SaveEntryResult,
    onDelete: (String) -> Unit,
) {
    val colors = IrisTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val amountFocusRequester = remember { FocusRequester() }
    val isEditing = existingEntry != null
    val isOpeningEntry = existingEntry?.type == TransactionType.OPENING

    var selectedType by remember(existingEntry?.id, initialType) {
        mutableStateOf(existingEntry?.type ?: initialType ?: TransactionType.DEBIT)
    }
    var amountRaw by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.let { formatEditableAmount(it.amountPaise) } ?: "")
    }
    var account by remember(existingEntry?.id, initialAccount) {
        mutableStateOf(existingEntry?.account ?: initialAccount ?: defaultAccount)
    }
    var toAccount by remember(existingEntry?.id, initialAccount) {
        mutableStateOf(
            existingEntry?.toAccount ?: if ((existingEntry?.account ?: initialAccount ?: defaultAccount) == AccountType.UPI) {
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
    var receiptPhotoName by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.receiptPhotoName)
    }
    var locationName by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.locationName.orEmpty())
    }
    var latitude by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.latitude)
    }
    var longitude by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.longitude)
    }
    var splitOwedRaw by remember(existingEntry?.id) {
        mutableStateOf(
            existingEntry?.splitOwedPaise?.takeIf { it > 0L }?.let { formatEditableAmount(it) } ?: "",
        )
    }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var photoStatusMessage by remember { mutableStateOf<String?>(null) }
    var showFullPhotoViewer by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var mediaLocationDeniedHint by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewLoaded by remember { mutableStateOf(false) }
    val addedTempPhotoFiles = remember(existingEntry?.id) { mutableStateListOf<String>() }
    var savedFinalPhotoName by remember(existingEntry?.id) { mutableStateOf<String?>(null) }
    var didSave by remember(existingEntry?.id) { mutableStateOf(false) }

    BackHandler(enabled = showFullPhotoViewer) {
        showFullPhotoViewer = false
    }

    DisposableEffect(existingEntry?.id) {
        onDispose {
            val keep = if (didSave) savedFinalPhotoName else existingEntry?.receiptPhotoName
            addedTempPhotoFiles
                .filter { it != keep }
                .forEach { ReceiptPhotoService.deleteReceiptFile(context, it) }
        }
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var negativeWarning by remember { mutableStateOf<SaveEntryResult.ConfirmNegative?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMatchCashDialog by remember { mutableStateOf(false) }
    var matchCashInput by remember { mutableStateOf("") }
    var matchCashError by remember { mutableStateOf<String?>(null) }

    val quickRepeatSuggestions = remember(transactions, selectedType, categories, isEditing) {
        if (isEditing) emptyList() else EntrySuggestions.quickRepeats(transactions, selectedType, categories)
    }
    val noteSuggestions = remember(transactions, note) {
        EntrySuggestions.noteSuggestions(transactions, note)
    }
    val locationSuggestions = remember(transactions, locationName) {
        EntrySuggestions.locationSuggestions(transactions, locationName)
    }

    fun cleanupUnsavedTempPhotos(keepFileName: String? = existingEntry?.receiptPhotoName) {
        val toRemove = addedTempPhotoFiles.filter { it != keepFileName }
        toRemove.forEach { ReceiptPhotoService.deleteReceiptFile(context, it) }
        addedTempPhotoFiles.removeAll(toRemove.toSet())
    }

    fun handleBack() {
        cleanupUnsavedTempPhotos(keepFileName = existingEntry?.receiptPhotoName)
        onBack()
    }

    fun importReceipt(uri: Uri, tryOriginalForLocation: Boolean, deleteTempFile: File? = null) {
        isImportingPhoto = true
        photoStatusMessage = null
        scope.launch {
            val imported = try {
                ReceiptPhotoService.importFromUri(
                    context = context,
                    sourceUri = uri,
                    tryOriginalForLocation = tryOriginalForLocation,
                )
            } finally {
                deleteTempFile?.delete()
            }
            isImportingPhoto = false
            if (imported == null) {
                photoStatusMessage = "Could not read that photo. Please try another image."
                return@launch
            }
            addedTempPhotoFiles.add(imported.fileName)
            receiptPhotoName = imported.fileName
            if (imported.latitude != null && imported.longitude != null) {
                latitude = imported.latitude
                longitude = imported.longitude
                locationName = imported.locationName.orEmpty()
                photoStatusMessage = "Location captured from photo."
                mediaLocationDeniedHint = false
            } else {
                latitude = null
                longitude = null
                photoStatusMessage = if (mediaLocationDeniedHint) {
                    "Location access was denied — type where you bought it below."
                } else {
                    "No GPS location found in photo — you can type where you bought it."
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
        onSuppressAutoLock(false)
        val tempFile = pendingCameraFile
        pendingCameraFile = null
        if (saved && tempFile != null && tempFile.exists()) {
            importReceipt(
                uri = Uri.fromFile(tempFile),
                tryOriginalForLocation = false,
                deleteTempFile = tempFile,
            )
        } else {
            tempFile?.delete()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        onSuppressAutoLock(false)
        if (uri != null) {
            importReceipt(uri = uri, tryOriginalForLocation = true)
        }
    }

    val mediaLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        mediaLocationDeniedHint = !granted
        onSuppressAutoLock(true)
        runCatching { galleryLauncher.launch("image/*") }.onFailure {
            onSuppressAutoLock(false)
            photoStatusMessage = "Could not open gallery."
        }
    }

    fun launchCamera() {
        focusManager.clearFocus()
        val (tempFile, uri) = ReceiptPhotoService.createCameraCaptureTarget(context)
        pendingCameraFile = tempFile
        onSuppressAutoLock(true)
        runCatching { cameraLauncher.launch(uri) }.onFailure {
            onSuppressAutoLock(false)
            tempFile.delete()
            pendingCameraFile = null
            photoStatusMessage = "No camera app found on this phone."
        }
    }

    fun launchGallery() {
        focusManager.clearFocus()
        mediaLocationDeniedHint = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !ReceiptPhotoService.hasMediaLocationPermission(context)
        ) {
            onSuppressAutoLock(true)
            mediaLocationPermissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            onSuppressAutoLock(true)
            runCatching { galleryLauncher.launch("image/*") }.onFailure {
                onSuppressAutoLock(false)
                photoStatusMessage = "Could not open gallery."
            }
        }
    }

    fun removeCurrentPhoto() {
        receiptPhotoName = null
        latitude = null
        longitude = null
        photoStatusMessage = null
        showFullPhotoViewer = false
    }

    LaunchedEffect(receiptPhotoName) {
        val currentName = receiptPhotoName
        if (currentName.isNullOrBlank()) {
            previewBitmap = null
            previewLoaded = false
            return@LaunchedEffect
        }
        previewLoaded = false
        previewBitmap = withContext(Dispatchers.IO) {
            ReceiptPhotoService.loadPreviewBitmap(
                ReceiptPhotoService.receiptFile(context, currentName),
                maxSizePx = 1000,
            )
        }
        previewLoaded = true
    }

    LaunchedEffect(existingEntry?.id) {
        if (!isEditing) {
            amountFocusRequester.requestFocus()
        }
    }

    fun attemptSave(allowNegative: Boolean = false) {
        focusManager.clearFocus()
        val finalPhotoName = receiptPhotoName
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
            finalPhotoName,
            locationName,
            latitude,
            longitude,
            if (selectedType == TransactionType.DEBIT) splitOwedRaw else "",
        )
        when (result) {
            is SaveEntryResult.Saved -> {
                didSave = true
                savedFinalPhotoName = finalPhotoName
                cleanupUnsavedTempPhotos(keepFileName = finalPhotoName)
                val oldPhoto = existingEntry?.receiptPhotoName
                if (!oldPhoto.isNullOrBlank() && oldPhoto != finalPhotoName) {
                    ReceiptPhotoService.deleteReceiptFile(context, oldPhoto)
                }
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
            navigationIcon = { IrisBackButton(onClick = ::handleBack) },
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

                    if (!isEditing && quickRepeatSuggestions.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                IrisText(
                                    "Quick repeat",
                                    style = IrisTheme.typography.caption,
                                    color = colors.contentSecondary,
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                )
                                IrisChipRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                                    items(quickRepeatSuggestions.size) { index ->
                                        val suggestion = quickRepeatSuggestions[index]
                                        IrisChip(
                                            text = suggestion.label,
                                            selected = amountRaw == formatEditableAmount(suggestion.amountPaise) &&
                                                note == suggestion.note.orEmpty() &&
                                                selectedCategoryId == suggestion.categoryId,
                                            onClick = {
                                                amountRaw = formatEditableAmount(suggestion.amountPaise)
                                                account = suggestion.account
                                                if (selectedType == TransactionType.DEBIT) {
                                                    selectedCategoryId = suggestion.categoryId
                                                }
                                                note = suggestion.note.orEmpty()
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
                                if (!isEditing) {
                                    Spacer(Modifier.height(10.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        IrisChip(
                                            text = "ATM withdrawal",
                                            selected = account == AccountType.UPI && toAccount == AccountType.CASH,
                                            onClick = {
                                                account = AccountType.UPI
                                                toAccount = AccountType.CASH
                                                if (note.isBlank() || note == "Cash deposit") {
                                                    note = "ATM withdrawal"
                                                }
                                            },
                                        )
                                        IrisChip(
                                            text = "Cash deposit",
                                            selected = account == AccountType.CASH && toAccount == AccountType.UPI,
                                            onClick = {
                                                account = AccountType.CASH
                                                toAccount = AccountType.UPI
                                                if (note.isBlank() || note == "ATM withdrawal") {
                                                    note = "Cash deposit"
                                                }
                                            },
                                        )
                                    }
                                    if (onReconcileCashBalance != null) {
                                        Spacer(Modifier.height(10.dp))
                                        IrisChip(
                                            text = "Match actual Cash (${MoneyRules.formatInr(cashBalancePaise)})",
                                            selected = false,
                                            onClick = {
                                                matchCashInput = formatEditableAmount(cashBalancePaise.coerceAtLeast(0L))
                                                matchCashError = null
                                                showMatchCashDialog = true
                                            },
                                        )
                                    }
                                }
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
                            if (noteSuggestions.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                IrisChipRow(contentPadding = PaddingValues(0.dp)) {
                                    items(noteSuggestions.size) { index ->
                                        val suggested = noteSuggestions[index]
                                        IrisChip(
                                            text = suggested,
                                            selected = false,
                                            onClick = { note = suggested },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedType == TransactionType.DEBIT) {
                        item {
                            val totalPaise = MoneyRules.parseRupeesToPaise(amountRaw) ?: 0L
                            val owedPaise = MoneyRules.parseRupeesToPaise(splitOwedRaw) ?: 0L
                            val yourSharePaise = (totalPaise - owedPaise).coerceAtLeast(0L)
                            val isSettled = existingEntry?.splitSettled == true
                            val pendingSettlement = existingEntry != null && existingEntry.isPendingSplit()

                            IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                IrisText(
                                    "Split with friends (optional)",
                                    style = IrisTheme.typography.sectionHeader,
                                    color = colors.contentSecondary,
                                )
                                Spacer(Modifier.height(8.dp))
                                if (totalPaise > 0L && !isSettled) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(2, 3, 4).forEach { people ->
                                            val sharePerPerson = totalPaise / people.toLong()
                                            val friendsOwe = (totalPaise - sharePerPerson).coerceAtLeast(0L)
                                            IrisChip(
                                                text = "Split /$people",
                                                selected = owedPaise == friendsOwe && friendsOwe > 0L,
                                                onClick = {
                                                    splitOwedRaw = formatEditableAmount(friendsOwe)
                                                    errorMessage = null
                                                },
                                            )
                                        }
                                        if (splitOwedRaw.isNotEmpty()) {
                                            IrisChip(
                                                text = "Clear",
                                                selected = false,
                                                onClick = { splitOwedRaw = "" },
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                                IrisTextField(
                                    value = splitOwedRaw,
                                    onValueChange = {
                                        if (!isSettled) {
                                            splitOwedRaw = sanitizeMoneyInput(it)
                                            errorMessage = null
                                        }
                                    },
                                    label = "Owed back to you (₹)",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                )
                                if (totalPaise > 0L && owedPaise in 1L..totalPaise) {
                                    Spacer(Modifier.height(6.dp))
                                    val settledSource = existingEntry
                                    IrisText(
                                        text = if (isSettled) {
                                            "Split settled · ${MoneyRules.formatInr(settledSource.splitOwedPaise)} repaid (your share ${MoneyRules.formatInr(yourSharePaise)})"
                                        } else {
                                            "Your share: ${MoneyRules.formatInr(yourSharePaise)} · Reports count only your share"
                                        },
                                        style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                        color = if (isSettled) ExpenseSemanticColors.Income else colors.contentSecondary,
                                    )
                                }
                                if (pendingSettlement && onSettleSplit != null) {
                                    val settleEntry = existingEntry
                                    Spacer(Modifier.height(10.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        IrisChip(
                                            text = "Mark settled → UPI",
                                            selected = false,
                                            onClick = {
                                                if (onSettleSplit(settleEntry.id, AccountType.UPI)) {
                                                    didSave = true
                                                    cleanupUnsavedTempPhotos(keepFileName = settleEntry.receiptPhotoName)
                                                    onBack()
                                                }
                                            },
                                        )
                                        IrisChip(
                                            text = "Mark settled → Cash",
                                            selected = false,
                                            onClick = {
                                                if (onSettleSplit(settleEntry.id, AccountType.CASH)) {
                                                    didSave = true
                                                    cleanupUnsavedTempPhotos(keepFileName = settleEntry.receiptPhotoName)
                                                    onBack()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { IrisSectionHeader("Bill photo & location", topPadding = 8.dp) }
                    item {
                        IrisCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            when {
                                isImportingPhoto -> {
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        IrisLoadingSpinner(size = 18.dp, color = colors.content, strokeWidth = 2.dp)
                                        IrisText(
                                            "Saving bill photo & checking location...",
                                            style = IrisTheme.typography.bodySmall,
                                            color = colors.contentSecondary,
                                        )
                                    }
                                }
                                receiptPhotoName.isNullOrBlank() -> {
                                    IrisText(
                                        "Save a photo of the combined bill so you can check each item and shop location later.",
                                        style = IrisTheme.typography.caption,
                                        color = colors.contentSecondary,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CompactPhotoSourcePill(
                                            text = "Camera",
                                            icon = ExpenseIcons.Camera,
                                            onClick = ::launchCamera,
                                            modifier = Modifier.weight(1f),
                                        )
                                        CompactPhotoSourcePill(
                                            text = "Gallery",
                                            icon = ExpenseIcons.Photo,
                                            onClick = ::launchGallery,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                else -> {
                                    val thumbShape = SmoothRoundedCornerShape(16.dp, smoothing = 0.55f)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(168.dp)
                                            .clip(thumbShape)
                                            .background(colors.surfaceVariant)
                                            .irisClickable(onClick = { showFullPhotoViewer = true }),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when {
                                            !previewLoaded -> {
                                                IrisLoadingSpinner(size = 22.dp, color = colors.content, strokeWidth = 2.dp)
                                            }
                                            previewBitmap != null -> {
                                                Image(
                                                    bitmap = previewBitmap!!.asImageBitmap(),
                                                    contentDescription = "Bill photo preview",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                Box(
                                                    Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(8.dp)
                                                        .clip(IrisTheme.shapes.pill)
                                                        .background(Color.Black.copy(alpha = 0.6f))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                                ) {
                                                    IrisText(
                                                        "Tap to zoom",
                                                        style = IrisTheme.typography.caption,
                                                        color = Color.White,
                                                    )
                                                }
                                            }
                                            else -> {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.padding(16.dp),
                                                ) {
                                                    IrisIcon(
                                                        ExpenseIcons.Photo,
                                                        null,
                                                        tint = colors.contentSecondary,
                                                        size = 28.dp,
                                                    )
                                                    IrisText(
                                                        "Bill photo stored in Google Drive. Pull down to refresh.",
                                                        style = IrisTheme.typography.caption,
                                                        color = colors.contentSecondary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        IrisTextButton("Camera", onClick = ::launchCamera, color = colors.content)
                                        IrisTextButton("Gallery", onClick = ::launchGallery, color = colors.content)
                                        Spacer(Modifier.weight(1f))
                                        IrisTextButton("Remove", onClick = ::removeCurrentPhoto, color = colors.destructive)
                                    }
                                }
                            }

                            if (!photoStatusMessage.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                IrisText(
                                    photoStatusMessage!!,
                                    style = IrisTheme.typography.caption,
                                    color = colors.contentSecondary,
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            IrisTextField(
                                value = locationName,
                                onValueChange = { locationName = it },
                                label = "Where / Location (optional)",
                                placeholder = "Auto-filled from photo GPS or type shop name",
                                leadingIcon = ExpenseIcons.LocationPin,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                            )
                            if (locationSuggestions.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                IrisChipRow(contentPadding = PaddingValues(0.dp)) {
                                    items(locationSuggestions.size) { index ->
                                        val loc = locationSuggestions[index]
                                        IrisChip(
                                            text = loc.locationName,
                                            selected = false,
                                            onClick = {
                                                locationName = loc.locationName
                                                if (latitude == null && longitude == null) {
                                                    latitude = loc.latitude
                                                    longitude = loc.longitude
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            val lat = latitude
                            val lng = longitude
                            if (lat != null && lng != null) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IrisText(
                                        ReceiptPhotoService.formatCoordinates(lat, lng),
                                        style = IrisTheme.typography.caption.copy(fontFeatureSettings = "tnum"),
                                        color = colors.contentTertiary,
                                    )
                                    IrisTextButton(
                                        text = "Open in Maps",
                                        onClick = {
                                            onSuppressAutoLock(true)
                                            ReceiptPhotoService.openInMaps(context, lat, lng, locationName)
                                        },
                                        color = colors.content,
                                    )
                                }
                            }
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
                        text = "Save",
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
                    cleanupUnsavedTempPhotos(keepFileName = existingEntry.receiptPhotoName)
                    onDelete(it.id)
                    onBack()
                }
            },
        )

        IrisInputDialog(
            visible = showMatchCashDialog,
            onDismissRequest = { showMatchCashDialog = false },
            title = "Match wallet cash",
            message = matchCashError
                ?: "Current balance is ${MoneyRules.formatInr(cashBalancePaise)}. Enter the actual cash in your wallet (₹) to auto-record the difference.",
            value = matchCashInput,
            onValueChange = {
                matchCashInput = sanitizeMoneyInput(it)
                matchCashError = null
            },
            placeholder = "0.00",
            confirmText = "Apply",
            dismissText = "Cancel",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            onConfirm = { entered ->
                val handler = onReconcileCashBalance ?: return@IrisInputDialog
                when (val result = handler(entered)) {
                    is SaveEntryResult.Saved -> {
                        showMatchCashDialog = false
                        didSave = true
                        cleanupUnsavedTempPhotos(keepFileName = existingEntry?.receiptPhotoName)
                        onBack()
                    }
                    is SaveEntryResult.Error -> matchCashError = result.message
                    is SaveEntryResult.ConfirmNegative -> matchCashError = "Enter a non-negative Cash amount."
                }
            },
        )

        val currentPhoto = receiptPhotoName
        if (showFullPhotoViewer && !currentPhoto.isNullOrBlank()) {
            ReceiptPhotoViewerOverlay(
                fileName = currentPhoto,
                locationName = locationName.takeIf { it.isNotBlank() },
                latitude = latitude,
                longitude = longitude,
                onOpenInMaps = if (latitude != null && longitude != null) {
                    {
                        onSuppressAutoLock(true)
                        ReceiptPhotoService.openInMaps(context, latitude!!, longitude!!, locationName)
                    }
                } else {
                    null
                },
                onRemove = ::removeCurrentPhoto,
                onDismiss = { showFullPhotoViewer = false },
            )
        }
    }
}

private fun formatEditableAmount(paise: Long): String {
    val rupees = paise / 100L
    val rem = paise % 100L
    return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
}

@Composable
private fun CompactPhotoSourcePill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = IrisTheme.colors
    val shape = IrisTheme.shapes.pill
    Box(
        modifier
            .defaultMinSize(minHeight = 46.dp)
            .touchMotion(shape = shape, highlightAlpha = 0f)
            .clip(shape)
            .background(colors.surfaceVariant)
            .buttonRim(shape, if (colors.isDark) 0.14f else 0.8f)
            .touchGlow(strength = 0.14f)
            .irisClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IrisIcon(icon, null, tint = colors.content, size = 18.dp)
            IrisText(
                text,
                style = IrisTheme.typography.button,
                color = colors.content,
                maxLines = 1,
            )
        }
    }
}
