package com.jenil.expensetracker.features

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.data.ExpenseDatabaseProvider
import com.jenil.expensetracker.data.SharedPreferencesUserPreferences
import com.jenil.expensetracker.domain.AppRoute
import com.jenil.expensetracker.domain.GoogleAuthOutcome
import com.jenil.expensetracker.domain.MainTab
import com.jenil.expensetracker.features.categories.CategoriesScreen
import com.jenil.expensetracker.features.entry.AddEditEntryScreen
import com.jenil.expensetracker.features.history.HistoryScreen
import com.jenil.expensetracker.features.home.HomeScreen
import com.jenil.expensetracker.features.reports.ReportsScreen
import com.jenil.expensetracker.features.settings.SettingsScreen
import com.jenil.expensetracker.features.setup.FirstSetupScreen
import com.jenil.expensetracker.features.welcome.WelcomeScreen
import com.jenil.expensetracker.services.GoogleAuthService
import com.jenil.expensetracker.ui.components.ExpensePlusButton
import com.jenil.expensetracker.ui.components.UndoToastPill
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import dev.irisui.core.IrisIcons
import dev.irisui.navigation.IrisBottomNavPill
import dev.irisui.navigation.IrisPageHost
import dev.irisui.navigation.IrisScaffold
import dev.irisui.navigation.IrisTopBar
import dev.irisui.navigation.NavItem
import dev.irisui.navigation.rememberPageStack
import dev.irisui.navigation.titleScrollOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MainNavItems = listOf(
    NavItem(MainTab.Home.label, IrisIcons.Home, IrisIcons.HomeFilled),
    NavItem(MainTab.History.label, ExpenseIcons.History, ExpenseIcons.HistoryFilled),
    NavItem(MainTab.Reports.label, ExpenseIcons.Reports, ExpenseIcons.ReportsFilled),
    NavItem(MainTab.Settings.label, ExpenseIcons.Settings, ExpenseIcons.SettingsFilled),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Top-level navigation shell connecting all 8 screens with SQLite persistence,
 * Google login / Guest mode, and ColorOS 17 critically-damped transitions.
 */
@Composable
fun AppShell() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()

    val controller = remember(context) {
        ExpenseController(
            repository = ExpenseDatabaseProvider.getRepository(context),
            preferences = SharedPreferencesUserPreferences(context),
        )
    }
    val authService = remember { GoogleAuthService() }

    var uiState by remember { mutableStateOf(controller.state) }
    var isAuthBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var pendingAuthEmail by remember { mutableStateOf<String?>(null) }
    var onAuthSucceededCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun syncState() {
        uiState = controller.state
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        isAuthBusy = false
        val email = pendingAuthEmail
        pendingAuthEmail = null
        val hostActivity = activity
        if (hostActivity == null || email == null) return@rememberLauncherForActivityResult
        if (activityResult.resultCode != Activity.RESULT_OK) {
            authError = "Drive permission was cancelled. Please try again."
            onAuthSucceededCallback = null
            return@rememberLauncherForActivityResult
        }
        when (val outcome = authService.handleAuthorizationResult(hostActivity, email, activityResult.data)) {
            is GoogleAuthOutcome.SignedIn -> {
                controller.completeGoogleLogin(outcome.email, outcome.driveAuthorized)
                syncState()
                authError = null
                onAuthSucceededCallback?.invoke()
            }
            GoogleAuthOutcome.Cancelled -> authError = "Drive permission was cancelled."
            GoogleAuthOutcome.NotConfigured -> {
                authError = "Google login is not configured yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
            }
            is GoogleAuthOutcome.Error -> authError = outcome.message
            is GoogleAuthOutcome.NeedsResolution -> Unit
        }
        onAuthSucceededCallback = null
    }

    fun startGoogleLogin(onSuccess: (() -> Unit)? = null) {
        val hostActivity = activity ?: run {
            authError = "Could not open Google login right now."
            return
        }
        if (isAuthBusy) return
        authError = null
        isAuthBusy = true
        onAuthSucceededCallback = onSuccess
        scope.launch {
            when (val outcome = authService.signInAndRequestDriveScope(hostActivity)) {
                is GoogleAuthOutcome.SignedIn -> {
                    isAuthBusy = false
                    controller.completeGoogleLogin(outcome.email, outcome.driveAuthorized)
                    syncState()
                    authError = null
                    onAuthSucceededCallback?.invoke()
                    onAuthSucceededCallback = null
                }
                is GoogleAuthOutcome.NeedsResolution -> {
                    val sender = outcome.resolutionIntentSender as IntentSender
                    pendingAuthEmail = outcome.email
                    driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
                GoogleAuthOutcome.Cancelled -> {
                    isAuthBusy = false
                    authError = "Google login was cancelled."
                    onAuthSucceededCallback = null
                }
                GoogleAuthOutcome.NotConfigured -> {
                    isAuthBusy = false
                    authError = "Google login isn't set up yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
                    onAuthSucceededCallback = null
                }
                is GoogleAuthOutcome.Error -> {
                    isAuthBusy = false
                    authError = outcome.message
                    onAuthSucceededCallback = null
                }
            }
        }
    }

    fun logoutGoogle() {
        authError = null
        controller.logoutGoogle()
        syncState()
        val hostActivity = activity ?: return
        scope.launch { authService.signOut(hostActivity) }
    }

    // Auto-dismiss Undo capsule after 5 seconds.
    LaunchedEffect(uiState.undoDeletedId) {
        if (uiState.undoDeletedId != null) {
            delay(5_000L)
            controller.dismissUndo()
            syncState()
        }
    }

    if (!uiState.setupCompleted) {
        val onboardingStack = rememberPageStack<AppRoute>(AppRoute.Welcome)
        IrisPageHost(onboardingStack) { route ->
            when (route) {
                AppRoute.Welcome -> WelcomeScreen(
                    isAuthBusy = isAuthBusy,
                    authError = authError,
                    onContinueWithGoogle = {
                        startGoogleLogin(onSuccess = { onboardingStack.push(AppRoute.FirstSetup) })
                    },
                    onConfirmGuest = {
                        authError = null
                        controller.continueAsGuest()
                        syncState()
                        onboardingStack.push(AppRoute.FirstSetup)
                    },
                )
                else -> FirstSetupScreen(
                    onBack = { onboardingStack.pop() },
                    onSaveOpeningBalances = { upiRaw, cashRaw ->
                        val error = controller.completeFirstSetup(upiRaw, cashRaw)
                        if (error == null) syncState()
                        error
                    },
                )
            }
        }
    } else {
        val mainStack = rememberPageStack<AppRoute>(AppRoute.Main)
        IrisPageHost(mainStack) { route ->
            when (route) {
                is AppRoute.AddEditEntry -> {
                    val existing = route.entryId?.let { controller.getEntryById(it) }
                    AddEditEntryScreen(
                        existingEntry = existing,
                        defaultAccount = uiState.lastUsedAccount,
                        categories = uiState.categories,
                        onBack = { mainStack.pop() },
                        onSave = { editingId, type, amountRaw, account, toAccount, categoryId, note, dateTimeMillis, allowNegative ->
                            val result = controller.saveEntry(
                                editingId = editingId,
                                type = type,
                                amountRaw = amountRaw,
                                account = account,
                                toAccount = toAccount,
                                categoryId = categoryId,
                                note = note,
                                dateTimeMillis = dateTimeMillis,
                                allowNegative = allowNegative,
                            )
                            if (result is SaveEntryResult.Saved) syncState()
                            result
                        },
                        onDelete = { id ->
                            controller.deleteEntry(id)
                            syncState()
                        },
                    )
                }

                AppRoute.Categories -> CategoriesScreen(
                    onBack = { mainStack.pop() },
                )

                else -> MainTabsShell(
                    uiState = uiState,
                    isAuthBusy = isAuthBusy,
                    authError = authError,
                    onOpenAddEntry = { mainStack.push(AppRoute.AddEditEntry()) },
                    onEditEntry = { id -> mainStack.push(AppRoute.AddEditEntry(entryId = id)) },
                    onOpenCategories = { mainStack.push(AppRoute.Categories) },
                    onLoginWithGoogle = { startGoogleLogin() },
                    onLogout = ::logoutGoogle,
                    onUndoDelete = {
                        controller.undoLastDelete()
                        syncState()
                    },
                )
            }
        }
    }
}

@Composable
private fun MainTabsShell(
    uiState: ExpenseUiState,
    isAuthBusy: Boolean,
    authError: String?,
    onOpenAddEntry: () -> Unit,
    onEditEntry: (String) -> Unit,
    onOpenCategories: () -> Unit,
    onLoginWithGoogle: () -> Unit,
    onLogout: () -> Unit,
    onUndoDelete: () -> Unit,
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = MainTab.entries[selectedIndex]

    val homeListState = rememberLazyListState()
    val historyListState = rememberLazyListState()
    val reportsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val currentScrollOffset = when (selectedTab) {
        MainTab.Home -> homeListState.titleScrollOffset()
        MainTab.History -> historyListState.titleScrollOffset()
        MainTab.Reports -> reportsListState.titleScrollOffset()
        MainTab.Settings -> settingsListState.titleScrollOffset()
    }

    val density = LocalDensity.current
    val blurStart = with(density) { 6.dp.toPx() }
    val titleStart = with(density) { 40.dp.toPx() }
    val titleEnd = with(density) { 72.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        IrisScaffold(
            topBar = {
                IrisTopBar(
                    title = selectedTab.label,
                    titleAlpha = { ((currentScrollOffset() - titleStart) / (titleEnd - titleStart)).coerceIn(0f, 1f) },
                )
            },
            topBlurAlpha = { (currentScrollOffset() / blurStart).coerceIn(0f, 1f) },
            bottomBar = {
                IrisBottomNavPill(
                    items = MainNavItems,
                    selectedIndex = selectedIndex,
                    onSelectedChange = { selectedIndex = it },
                )
            },
            floatingActionButton = {
                ExpensePlusButton(onClick = onOpenAddEntry)
            },
        ) { padding: PaddingValues ->
            when (selectedTab) {
                MainTab.Home -> HomeScreen(
                    uiState = uiState,
                    listState = homeListState,
                    contentPadding = padding,
                    scrollOffset = currentScrollOffset,
                    onOpenAddEntry = onOpenAddEntry,
                    onEditEntry = onEditEntry,
                )

                MainTab.History -> HistoryScreen(
                    transactions = uiState.transactions,
                    categories = uiState.categories,
                    listState = historyListState,
                    contentPadding = padding,
                    scrollOffset = currentScrollOffset,
                    onEditEntry = onEditEntry,
                )

                MainTab.Reports -> ReportsScreen(
                    transactions = uiState.transactions,
                    categories = uiState.categories,
                    listState = reportsListState,
                    contentPadding = padding,
                    scrollOffset = currentScrollOffset,
                )

                MainTab.Settings -> SettingsScreen(
                    authState = uiState.authState,
                    isAuthBusy = isAuthBusy,
                    authError = authError,
                    listState = settingsListState,
                    contentPadding = padding,
                    scrollOffset = currentScrollOffset,
                    onLoginWithGoogle = onLoginWithGoogle,
                    onLogout = onLogout,
                    onOpenCategories = onOpenCategories,
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.undoDeletedId != null && uiState.undoMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp),
        ) {
            UndoToastPill(
                message = uiState.undoMessage.orEmpty(),
                onUndo = onUndoDelete,
            )
        }
    }
}
