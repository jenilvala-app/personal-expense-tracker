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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.jenil.expensetracker.services.BackupSyncCoordinator
import com.jenil.expensetracker.services.BackupSyncResult
import com.jenil.expensetracker.services.GoogleAuthService
import com.jenil.expensetracker.services.HttpGoogleDriveClient
import com.jenil.expensetracker.ui.components.ExpensePlusButton
import com.jenil.expensetracker.ui.components.ExpensePullToRefresh
import com.jenil.expensetracker.ui.components.UndoToastPill
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.LocalReducedMotion
import dev.irisui.core.IrisIcons
import dev.irisui.navigation.IrisBottomNavPill
import dev.irisui.navigation.IrisPageHost
import dev.irisui.navigation.IrisScaffold
import dev.irisui.navigation.IrisTopBar
import dev.irisui.navigation.IrisTopBarDefaults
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
 * Google login / Guest mode, Drive appDataFolder sync/restore, and ColorOS 17 transitions.
 */
@Composable
fun AppShell() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()

    val repository = remember(context) { ExpenseDatabaseProvider.getRepository(context) }
    val controller = remember(context) {
        ExpenseController(
            repository = repository,
            preferences = SharedPreferencesUserPreferences(context),
        )
    }
    val authService = remember { GoogleAuthService() }
    val syncCoordinator = remember(repository) {
        BackupSyncCoordinator(
            repository = repository,
            remoteClient = HttpGoogleDriveClient(),
        )
    }

    var uiState by remember { mutableStateOf(controller.state) }
    var isAuthBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var cachedAccessToken by remember { mutableStateOf<String?>(null) }
    var pendingAuthEmail by remember { mutableStateOf<String?>(null) }
    var onPostLoginNoBackupCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun syncState() {
        uiState = controller.state
    }

    val runDriveSyncRef = remember { arrayOfNulls<(String?, Boolean, (() -> Unit)?) -> Unit>(1) }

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
            onPostLoginNoBackupCallback = null
            return@rememberLauncherForActivityResult
        }
        when (val outcome = authService.handleAuthorizationResult(hostActivity, email, activityResult.data)) {
            is GoogleAuthOutcome.SignedIn -> {
                cachedAccessToken = outcome.accessToken
                controller.completeGoogleLogin(outcome.email, outcome.driveAuthorized)
                syncState()
                authError = null
                val callback = onPostLoginNoBackupCallback
                onPostLoginNoBackupCallback = null
                runDriveSyncRef[0]?.invoke(outcome.accessToken, false, callback)
            }
            GoogleAuthOutcome.Cancelled -> {
                authError = "Drive permission was cancelled."
                onPostLoginNoBackupCallback = null
            }
            GoogleAuthOutcome.NotConfigured -> {
                authError = "Google login is not configured yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
                onPostLoginNoBackupCallback = null
            }
            is GoogleAuthOutcome.Error -> {
                authError = outcome.message
                onPostLoginNoBackupCallback = null
            }
            is GoogleAuthOutcome.NeedsResolution -> Unit
        }
    }

    fun runDriveSync(tokenOverride: String?, allowRetryAuth: Boolean, onDoneNoBackup: (() -> Unit)?) {
        val email = controller.state.authState.email
        val hostActivity = activity
        if (!controller.state.authState.isGoogleSignedIn || email.isNullOrBlank() || hostActivity == null) {
            onDoneNoBackup?.invoke()
        } else if (!controller.state.isSyncing) {
            val changeVersionAtStart = controller.state.localChangeVersion
            controller.setSyncInProgress(true)
            syncState()
            scope.launch {
                val token = tokenOverride ?: cachedAccessToken ?: run {
                    when (val auth = authService.authorizeDriveAppData(hostActivity, email)) {
                        is GoogleAuthOutcome.SignedIn -> {
                            cachedAccessToken = auth.accessToken
                            auth.accessToken
                        }
                        is GoogleAuthOutcome.NeedsResolution -> {
                            controller.onSyncFailed("Please grant Google Drive permission to back up.")
                            syncState()
                            val sender = auth.resolutionIntentSender as IntentSender
                            pendingAuthEmail = email
                            onPostLoginNoBackupCallback = onDoneNoBackup
                            driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            return@launch
                        }
                        GoogleAuthOutcome.Cancelled -> {
                            controller.onSyncFailed("Drive permission cancelled.")
                            syncState()
                            onDoneNoBackup?.invoke()
                            return@launch
                        }
                        GoogleAuthOutcome.NotConfigured -> {
                            controller.onSyncFailed("Google login is not configured.")
                            syncState()
                            onDoneNoBackup?.invoke()
                            return@launch
                        }
                        is GoogleAuthOutcome.Error -> {
                            controller.onSyncFailed(auth.message)
                            syncState()
                            onDoneNoBackup?.invoke()
                            return@launch
                        }
                    }
                }

                if (token.isNullOrBlank()) {
                    controller.onSyncFailed("Could not obtain Drive access token.")
                    syncState()
                    onDoneNoBackup?.invoke()
                    return@launch
                }

                when (val result = syncCoordinator.sync(token)) {
                    is BackupSyncResult.Success -> {
                        controller.onSyncSucceeded(
                            syncedAtMillis = result.syncedAtMillis,
                            changeVersionAtStart = changeVersionAtStart,
                            restoredAnyActiveTransactions = result.restoredAnyActiveTransactions,
                        )
                        syncState()
                        // If remote backup had no entries yet, continue onboarding flow (e.g. First setup).
                        if (!controller.state.setupCompleted) {
                            onDoneNoBackup?.invoke()
                        }
                    }
                    BackupSyncResult.Unauthorized -> {
                        cachedAccessToken = null
                        if (allowRetryAuth) {
                            controller.setSyncInProgress(false)
                            syncState()
                            runDriveSyncRef[0]?.invoke(null, false, onDoneNoBackup)
                        } else {
                            controller.onSyncFailed("Session expired. Tap Back up now to sign in again.")
                            syncState()
                            onDoneNoBackup?.invoke()
                        }
                    }
                    is BackupSyncResult.Blocked -> {
                        controller.onSyncFailed(result.message)
                        syncState()
                        // Never move past Welcome into an empty setup that might confuse the user if Drive file is blocked.
                    }
                    is BackupSyncResult.Error -> {
                        controller.onSyncFailed(result.message)
                        syncState()
                        onDoneNoBackup?.invoke()
                    }
                }
            }
        }
    }
    runDriveSyncRef[0] = ::runDriveSync

    fun startGoogleLogin(onDoneNoBackup: (() -> Unit)? = null) {
        val hostActivity = activity ?: run {
            authError = "Could not open Google login right now."
            return
        }
        if (isAuthBusy) return
        authError = null
        isAuthBusy = true
        onPostLoginNoBackupCallback = onDoneNoBackup
        scope.launch {
            when (val outcome = authService.signInAndRequestDriveScope(hostActivity)) {
                is GoogleAuthOutcome.SignedIn -> {
                    isAuthBusy = false
                    cachedAccessToken = outcome.accessToken
                    controller.completeGoogleLogin(outcome.email, outcome.driveAuthorized)
                    syncState()
                    authError = null
                    val callback = onPostLoginNoBackupCallback
                    onPostLoginNoBackupCallback = null
                    // Sync immediately after login (downloads Drive backup FIRST before any upload).
                    runDriveSync(outcome.accessToken, false, callback)
                }
                is GoogleAuthOutcome.NeedsResolution -> {
                    val sender = outcome.resolutionIntentSender as IntentSender
                    pendingAuthEmail = outcome.email
                    driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
                GoogleAuthOutcome.Cancelled -> {
                    isAuthBusy = false
                    authError = "Google login was cancelled."
                    onPostLoginNoBackupCallback = null
                }
                GoogleAuthOutcome.NotConfigured -> {
                    isAuthBusy = false
                    authError = "Google login isn't set up yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
                    onPostLoginNoBackupCallback = null
                }
                is GoogleAuthOutcome.Error -> {
                    isAuthBusy = false
                    authError = outcome.message
                    onPostLoginNoBackupCallback = null
                }
            }
        }
    }

    fun logoutGoogle() {
        authError = null
        cachedAccessToken = null
        controller.logoutAndClearLocalData()
        syncState()
        val hostActivity = activity ?: return
        scope.launch { authService.signOut(hostActivity) }
    }

    // Trigger sync when app opens if already signed in with Google.
    LaunchedEffect(uiState.authState.isGoogleSignedIn) {
        if (uiState.authState.isGoogleSignedIn && !uiState.isSyncing) {
            runDriveSync(null, true, null)
        }
    }

    // Auto-refresh whenever returning to the app (ON_RESUME).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.refresh()
                syncState()
                if (controller.state.authState.isGoogleSignedIn && !controller.state.isSyncing) {
                    runDriveSync(null, true, null)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Trigger debounced sync shortly after local changes when signed in with Google.
    LaunchedEffect(uiState.localChangeVersion) {
        if (uiState.localChangeVersion > 0L && uiState.authState.isGoogleSignedIn) {
            delay(2_500L)
            runDriveSync(null, true, null)
        }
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
                    isAuthBusy = isAuthBusy || uiState.isSyncing,
                    authError = authError ?: uiState.lastBackupError,
                    onContinueWithGoogle = {
                        startGoogleLogin(onDoneNoBackup = { onboardingStack.push(AppRoute.FirstSetup) })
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
                    onBackupNow = { runDriveSync(null, true, null) },
                    onRefresh = {
                        controller.refresh()
                        syncState()
                        if (controller.state.authState.isGoogleSignedIn) {
                            runDriveSync(null, true, null)
                        }
                    },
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
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onUndoDelete: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { MainNavItems.size })
    val selectedIndex = pagerState.currentPage
    val selectedTab = MainTab.entries[selectedIndex]

    val homeListState = rememberLazyListState()
    val historyListState = rememberLazyListState()
    val reportsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val homeScrollOffset = homeListState.titleScrollOffset()
    val historyScrollOffset = historyListState.titleScrollOffset()
    val reportsScrollOffset = reportsListState.titleScrollOffset()
    val settingsScrollOffset = settingsListState.titleScrollOffset()

    val currentScrollOffset = when (selectedTab) {
        MainTab.Home -> homeScrollOffset
        MainTab.History -> historyScrollOffset
        MainTab.Reports -> reportsScrollOffset
        MainTab.Settings -> settingsScrollOffset
    }

    val density = LocalDensity.current
    val blurStart = with(density) { 6.dp.toPx() }
    val titleStart = with(density) { 40.dp.toPx() }
    val titleEnd = with(density) { 72.dp.toPx() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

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
                    onSelectedChange = { index ->
                        scope.launch {
                            if (reducedMotion) {
                                pagerState.scrollToPage(index)
                            } else {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                ExpensePlusButton(onClick = onOpenAddEntry)
            },
        ) { padding: PaddingValues ->
            ExpensePullToRefresh(
                isRefreshing = uiState.isSyncing,
                topIndicatorOffset = statusTop + IrisTopBarDefaults.Height,
                onRefresh = onRefresh,
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (MainTab.entries[page]) {
                        MainTab.Home -> HomeScreen(
                            uiState = uiState,
                            listState = homeListState,
                            contentPadding = padding,
                            scrollOffset = homeScrollOffset,
                            onOpenAddEntry = onOpenAddEntry,
                            onEditEntry = onEditEntry,
                        )

                        MainTab.History -> HistoryScreen(
                            transactions = uiState.transactions,
                            categories = uiState.categories,
                            listState = historyListState,
                            contentPadding = padding,
                            scrollOffset = historyScrollOffset,
                            onEditEntry = onEditEntry,
                        )

                        MainTab.Reports -> ReportsScreen(
                            transactions = uiState.transactions,
                            categories = uiState.categories,
                            listState = reportsListState,
                            contentPadding = padding,
                            scrollOffset = reportsScrollOffset,
                        )

                        MainTab.Settings -> SettingsScreen(
                            authState = uiState.authState,
                            isAuthBusy = isAuthBusy,
                            authError = authError,
                            isSyncing = uiState.isSyncing,
                            lastBackupAtMillis = uiState.lastBackupAtMillis,
                            lastBackupError = uiState.lastBackupError,
                            hasUnsyncedChanges = uiState.hasUnsyncedChanges,
                            listState = settingsListState,
                            contentPadding = padding,
                            scrollOffset = settingsScrollOffset,
                            onLoginWithGoogle = onLoginWithGoogle,
                            onBackupNow = onBackupNow,
                            onLogout = onLogout,
                            onOpenCategories = onOpenCategories,
                        )
                    }
                }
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
