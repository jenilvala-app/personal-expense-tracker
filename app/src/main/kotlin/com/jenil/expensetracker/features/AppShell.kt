package com.jenil.expensetracker.features

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentSender
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jenil.expensetracker.data.ExpenseDatabaseProvider
import com.jenil.expensetracker.data.SharedPreferencesUserPreferences
import com.jenil.expensetracker.domain.AccountType
import com.jenil.expensetracker.domain.AppRoute
import com.jenil.expensetracker.domain.CsvExporter
import com.jenil.expensetracker.domain.GoogleAuthOutcome
import com.jenil.expensetracker.domain.MainTab
import com.jenil.expensetracker.domain.TransactionType
import com.jenil.expensetracker.widget.ExpenseWidgetProvider
import com.jenil.expensetracker.features.categories.CategoriesScreen
import com.jenil.expensetracker.features.entry.AddEditEntryScreen
import com.jenil.expensetracker.features.history.HistoryScreen
import com.jenil.expensetracker.features.home.HomeScreen
import com.jenil.expensetracker.features.reports.ReportsScreen
import com.jenil.expensetracker.features.settings.SettingsScreen
import com.jenil.expensetracker.features.setup.FirstSetupScreen
import com.jenil.expensetracker.features.welcome.WelcomeScreen
import com.jenil.expensetracker.BuildConfig
import com.jenil.expensetracker.services.AppUpdateCheckOutcome
import com.jenil.expensetracker.services.AppUpdateInfo
import com.jenil.expensetracker.services.AppUpdateService
import com.jenil.expensetracker.services.BackupSyncCoordinator
import com.jenil.expensetracker.services.BackupSyncResult
import com.jenil.expensetracker.services.BiometricLockHelper
import com.jenil.expensetracker.services.CsvShareService
import com.jenil.expensetracker.services.DriveDeleteResult
import com.jenil.expensetracker.services.GoogleAuthService
import com.jenil.expensetracker.services.HttpGoogleDriveClient
import com.jenil.expensetracker.services.PdfStatementService
import com.jenil.expensetracker.services.ReceiptPhotoService
import com.jenil.expensetracker.services.ReceiptPhotoStore
import com.jenil.expensetracker.services.ReminderScheduler
import com.jenil.expensetracker.ui.components.AppUpdateDialog
import com.jenil.expensetracker.ui.components.AppUpdateDialogState
import com.jenil.expensetracker.ui.components.ExpensePlusButton
import com.jenil.expensetracker.ui.components.ExpensePrimaryButton
import com.jenil.expensetracker.ui.components.ExpensePullToRefresh
import com.jenil.expensetracker.ui.components.TopUpdateCornerButton
import com.jenil.expensetracker.ui.components.UndoToastPill
import java.io.File
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import com.jenil.expensetracker.ui.theme.LocalReducedMotion
import dev.irisui.core.IrisIcon
import dev.irisui.core.IrisIcons
import dev.irisui.core.IrisText
import dev.irisui.core.IrisTheme
import dev.irisui.effects.LocalBackdrop
import dev.irisui.effects.backdropSource
import dev.irisui.effects.rememberBackdrop
import dev.irisui.navigation.IrisBottomNavPill
import dev.irisui.navigation.IrisPageHost
import dev.irisui.navigation.IrisScaffold
import dev.irisui.navigation.IrisTopBar
import dev.irisui.navigation.IrisTopBarDefaults
import dev.irisui.navigation.NavItem
import dev.irisui.navigation.rememberPageStack
import dev.irisui.navigation.titleScrollOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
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
 * Google login / Guest mode, Drive appDataFolder sync/restore, daily reminders,
 * CSV export, category CRUD, optional biometric lock, and safe delete-all.
 */
@Composable
fun AppShell(
    quickLaunchAction: String? = null,
    onConsumeQuickLaunchAction: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val fragmentActivity = activity as? FragmentActivity
    val scope = rememberCoroutineScope()

    val repository = remember(context) { ExpenseDatabaseProvider.getRepository(context) }
    val controller = remember(context) {
        ExpenseController(
            repository = repository,
            preferences = SharedPreferencesUserPreferences(context),
        )
    }
    val authService = remember { GoogleAuthService() }
    val driveClient = remember { HttpGoogleDriveClient() }
    val photoStore = remember(context) {
        object : ReceiptPhotoStore {
            override fun exists(fileName: String): Boolean =
                ReceiptPhotoService.receiptFile(context, fileName).exists()

            override fun readBytes(fileName: String): ByteArray? =
                runCatching {
                    val file = ReceiptPhotoService.receiptFile(context, fileName)
                    if (file.exists()) file.readBytes() else null
                }.getOrNull()

            override fun writeBytes(fileName: String, bytes: ByteArray) {
                runCatching {
                    ReceiptPhotoService.receiptFile(context, fileName).writeBytes(bytes)
                }
            }
        }
    }
    val syncCoordinator = remember(repository, driveClient, photoStore) {
        BackupSyncCoordinator(
            repository = repository,
            remoteClient = driveClient,
            photoStore = photoStore,
        )
    }

    var uiState by remember { mutableStateOf(controller.state) }
    var isAuthBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var settingsMessage by remember { mutableStateOf<String?>(null) }
    var isDeletingAll by remember { mutableStateOf(false) }
    var cachedAccessToken by remember { mutableStateOf<String?>(null) }
    var pendingAuthEmail by remember { mutableStateOf<String?>(null) }
    var onPostLoginNoBackupCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var isAppLocked by remember { mutableStateOf(controller.state.appLockEnabled) }
    var suppressNextAutoLock by remember { mutableStateOf(false) }
    var activeSyncJob by remember { mutableStateOf<Job?>(null) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateDialogState by remember { mutableStateOf<AppUpdateDialogState>(AppUpdateDialogState.Hidden) }
    var hasAutoCheckedUpdate by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var activeUpdateCheckJob by remember { mutableStateOf<Job?>(null) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    var pendingInstallTarget by remember { mutableStateOf<Pair<AppUpdateInfo, File>?>(null) }

    fun syncState() {
        uiState = controller.state
        ExpenseWidgetProvider.updateAllWidgets(context)
    }

    fun triggerUnlockPrompt() {
        val host = fragmentActivity ?: return
        suppressNextAutoLock = true
        BiometricLockHelper.authenticate(
            activity = host,
            onSuccess = {
                isAppLocked = false
                suppressNextAutoLock = false
            },
            onError = {
                suppressNextAutoLock = false
            },
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        suppressNextAutoLock = false
        if (granted) {
            controller.setReminderEnabled(true)
            ReminderScheduler.scheduleDaily(context, controller.state.reminderHour, controller.state.reminderMinute)
            settingsMessage = "Daily reminder turned on."
            syncState()
        } else {
            controller.setReminderEnabled(false)
            settingsMessage = "Notification permission denied. Reminder stayed off."
            syncState()
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        suppressNextAutoLock = false
        val pending = pendingInstallTarget
        if (pending != null && AppUpdateService.canInstallPackages(context)) {
            pendingInstallTarget = null
            suppressNextAutoLock = true
            val launched = AppUpdateService.installApk(context, pending.second)
            if (!launched) {
                suppressNextAutoLock = false
            }
            updateDialogState = AppUpdateDialogState.ReadyToInstall(pending.first, pending.second)
        }
    }

    fun launchApkInstaller(info: AppUpdateInfo, apkFile: File) {
        if (!AppUpdateService.canInstallPackages(context)) {
            pendingInstallTarget = info to apkFile
            updateDialogState = AppUpdateDialogState.NeedsInstallPermission(info, apkFile)
            return
        }
        pendingInstallTarget = null
        suppressNextAutoLock = true
        val launched = AppUpdateService.installApk(context, apkFile)
        if (!launched) {
            suppressNextAutoLock = false
        }
        updateDialogState = AppUpdateDialogState.ReadyToInstall(info, apkFile)
    }

    fun startUpdateCheck(showResultDialog: Boolean) {
        if (showResultDialog) {
            if (updateDialogState is AppUpdateDialogState.Downloading) return
            val cached = availableUpdate
            if (cached != null) {
                updateDialogState = AppUpdateDialogState.Available(cached)
                return
            }
            updateDialogState = AppUpdateDialogState.Checking
        }
        activeUpdateCheckJob?.cancel()
        isCheckingUpdate = true
        activeUpdateCheckJob = scope.launch {
            try {
                when (val outcome = AppUpdateService.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                    is AppUpdateCheckOutcome.UpdateAvailable -> {
                        availableUpdate = outcome.info
                        updateDialogState = AppUpdateDialogState.Available(outcome.info)
                    }
                    is AppUpdateCheckOutcome.UpToDate -> {
                        availableUpdate = null
                        AppUpdateService.clearOldUpdateApks(context)
                        if (showResultDialog || updateDialogState is AppUpdateDialogState.Checking) {
                            updateDialogState = AppUpdateDialogState.UpToDate(outcome.latestTag)
                        }
                    }
                    is AppUpdateCheckOutcome.Error -> {
                        if (showResultDialog || updateDialogState is AppUpdateDialogState.Checking) {
                            updateDialogState = AppUpdateDialogState.Error(outcome.message)
                        }
                    }
                }
            } finally {
                isCheckingUpdate = false
            }
        }
    }

    fun startUpdateDownload(info: AppUpdateInfo) {
        updateDownloadJob?.cancel()
        pendingInstallTarget = null
        updateDialogState = AppUpdateDialogState.Downloading(info, 0L, info.sizeBytes)
        lateinit var job: Job
        job = scope.launch {
            val result = AppUpdateService.downloadApk(context, info) { downloaded, total ->
                scope.launch {
                    if (job.isActive && updateDialogState is AppUpdateDialogState.Downloading) {
                        updateDialogState = AppUpdateDialogState.Downloading(info, downloaded, total)
                    }
                }
            }
            if (!job.isActive) return@launch
            result.fold(
                onSuccess = { apkFile -> launchApkInstaller(info, apkFile) },
                onFailure = { error ->
                    updateDialogState = AppUpdateDialogState.Error(
                        error.localizedMessage ?: "Download failed. Please try again.",
                    )
                },
            )
        }
        updateDownloadJob = job
    }

    val runDriveSyncRef = remember { arrayOfNulls<(String?, Boolean, (() -> Unit)?) -> Unit>(1) }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        suppressNextAutoLock = false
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
        if (isDeletingAll) return
        val email = controller.state.authState.email
        val hostActivity = activity
        if (!controller.state.authState.isGoogleSignedIn || email.isNullOrBlank() || hostActivity == null) {
            onDoneNoBackup?.invoke()
        } else if (!controller.state.isSyncing) {
            val changeVersionAtStart = controller.state.localChangeVersion
            controller.setSyncInProgress(true)
            syncState()
            activeSyncJob = scope.launch {
                val token = tokenOverride ?: cachedAccessToken ?: run {
                    when (val auth = authService.authorizeDriveAppData(hostActivity, email)) {
                        is GoogleAuthOutcome.SignedIn -> {
                            cachedAccessToken = auth.accessToken
                            auth.accessToken
                        }
                        is GoogleAuthOutcome.NeedsResolution -> {
                            controller.onSyncFailed("Please grant Google Drive permission to back up.")
                            syncState()
                            suppressNextAutoLock = true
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
        settingsMessage = null
        isAuthBusy = true
        suppressNextAutoLock = true
        onPostLoginNoBackupCallback = onDoneNoBackup
        scope.launch {
            when (val outcome = authService.signInAndRequestDriveScope(hostActivity)) {
                is GoogleAuthOutcome.SignedIn -> {
                    suppressNextAutoLock = false
                    isAuthBusy = false
                    cachedAccessToken = outcome.accessToken
                    controller.completeGoogleLogin(outcome.email, outcome.driveAuthorized)
                    syncState()
                    authError = null
                    val callback = onPostLoginNoBackupCallback
                    onPostLoginNoBackupCallback = null
                    runDriveSync(outcome.accessToken, false, callback)
                }
                is GoogleAuthOutcome.NeedsResolution -> {
                    val sender = outcome.resolutionIntentSender as IntentSender
                    pendingAuthEmail = outcome.email
                    driveResolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
                GoogleAuthOutcome.Cancelled -> {
                    suppressNextAutoLock = false
                    isAuthBusy = false
                    authError = "Google login was cancelled."
                    onPostLoginNoBackupCallback = null
                }
                GoogleAuthOutcome.NotConfigured -> {
                    suppressNextAutoLock = false
                    isAuthBusy = false
                    authError = "Google login isn't set up yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
                    onPostLoginNoBackupCallback = null
                }
                is GoogleAuthOutcome.Error -> {
                    suppressNextAutoLock = false
                    isAuthBusy = false
                    authError = outcome.message
                    onPostLoginNoBackupCallback = null
                }
            }
        }
    }

    fun logoutGoogle() {
        authError = null
        settingsMessage = null
        cachedAccessToken = null
        ReminderScheduler.cancel(context)
        ReceiptPhotoService.clearAllReceipts(context)
        isAppLocked = false
        controller.logoutAndClearLocalData()
        syncState()
        val hostActivity = activity ?: return
        scope.launch { authService.signOut(hostActivity) }
    }

    fun toggleReminder(enable: Boolean) {
        settingsMessage = null
        if (!enable) {
            ReminderScheduler.cancel(context)
            controller.setReminderEnabled(false)
            syncState()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            suppressNextAutoLock = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            controller.setReminderEnabled(true)
            ReminderScheduler.scheduleDaily(context, controller.state.reminderHour, controller.state.reminderMinute)
            settingsMessage = "Daily reminder turned on."
            syncState()
        }
    }

    fun toggleAppLock(enable: Boolean) {
        settingsMessage = null
        val host = fragmentActivity ?: return
        if (!BiometricLockHelper.canAuthenticate(host)) {
            settingsMessage = "Set up a fingerprint or screen lock PIN in phone Settings first."
            return
        }
        suppressNextAutoLock = true
        BiometricLockHelper.authenticate(
            activity = host,
            title = if (enable) "Enable App Lock" else "Disable App Lock",
            subtitle = "Verify with fingerprint or phone PIN",
            onSuccess = {
                suppressNextAutoLock = false
                controller.setAppLockEnabled(enable)
                isAppLocked = false
                settingsMessage = if (enable) "App lock enabled." else "App lock turned off."
                syncState()
            },
            onError = { message ->
                suppressNextAutoLock = false
                settingsMessage = message
            },
        )
    }

    fun deleteAllDataEverywhere() {
        if (isDeletingAll) return
        settingsMessage = null
        authError = null
        isDeletingAll = true
        val priorSyncJob = activeSyncJob
        activeSyncJob = null
        controller.setSyncInProgress(false)
        syncState()
        scope.launch {
            // Wait for any in-flight sync to stop before deleting from Drive,
            // so it can never re-upload right after deletion finishes.
            priorSyncJob?.cancelAndJoin()
            val email = controller.state.authState.email
            val hostActivity = activity
            if (controller.state.authState.isGoogleSignedIn && !email.isNullOrBlank() && hostActivity != null) {
                var token = cachedAccessToken ?: when (val auth = authService.authorizeDriveAppData(hostActivity, email)) {
                    is GoogleAuthOutcome.SignedIn -> {
                        cachedAccessToken = auth.accessToken
                        auth.accessToken
                    }
                    else -> null
                }
                if (token.isNullOrBlank()) {
                    isDeletingAll = false
                    settingsMessage = "Could not connect to Google Drive to delete your backup. Try again when online."
                    return@launch
                }
                var result = driveClient.deleteBackup(token)
                if (result is DriveDeleteResult.Unauthorized) {
                    cachedAccessToken = null
                    token = when (val auth = authService.authorizeDriveAppData(hostActivity, email)) {
                        is GoogleAuthOutcome.SignedIn -> auth.accessToken
                        else -> null
                    }
                    if (!token.isNullOrBlank()) {
                        result = driveClient.deleteBackup(token)
                    }
                }
                if (result is DriveDeleteResult.OfflineOrError || result is DriveDeleteResult.Unauthorized) {
                    isDeletingAll = false
                    settingsMessage = if (result is DriveDeleteResult.OfflineOrError) {
                        result.message
                    } else {
                        "Drive session expired. Sign in again before deleting cloud backup."
                    }
                    return@launch
                }
            }

            ReminderScheduler.cancel(context)
            ReceiptPhotoService.clearAllReceipts(context)
            cachedAccessToken = null
            isAppLocked = false
            controller.logoutAndClearLocalData()
            syncState()
            isDeletingAll = false
            hostActivity?.let { authService.signOut(it) }
        }
    }

    // Trigger initial sync on open if signed in with Google.
    LaunchedEffect(uiState.authState.isGoogleSignedIn) {
        if (uiState.authState.isGoogleSignedIn && !uiState.isSyncing && !isAppLocked) {
            runDriveSync(null, true, null)
        }
    }

    // Prompt biometric unlock automatically on initial locked state.
    LaunchedEffect(isAppLocked) {
        if (isAppLocked) {
            triggerUnlockPrompt()
        }
    }

    // Lock on background (ON_STOP) when App Lock is enabled; auto-refresh on resume (ON_RESUME).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val changing = activity?.isChangingConfigurations == true
                    if (controller.state.appLockEnabled && !changing && !suppressNextAutoLock) {
                        isAppLocked = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    suppressNextAutoLock = false
                    controller.refresh()
                    syncState()
                    if (!isAppLocked && !isDeletingAll && controller.state.authState.isGoogleSignedIn && !controller.state.isSyncing) {
                        runDriveSync(null, true, null)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Trigger debounced sync shortly after local changes when signed in with Google.
    LaunchedEffect(uiState.localChangeVersion, isDeletingAll) {
        if (uiState.localChangeVersion > 0L && uiState.authState.isGoogleSignedIn && !isDeletingAll) {
            delay(2_500L)
            if (!isDeletingAll) {
                runDriveSync(null, true, null)
            }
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

    // Check GitHub Releases once on app open when setup is complete and unlocked.
    LaunchedEffect(uiState.setupCompleted, isAppLocked) {
        if (uiState.setupCompleted && !isAppLocked && !hasAutoCheckedUpdate) {
            hasAutoCheckedUpdate = true
            delay(700L)
            startUpdateCheck(showResultDialog = false)
        }
    }

    Box(Modifier.fillMaxSize()) {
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
            LaunchedEffect(quickLaunchAction, isAppLocked) {
                if (!isAppLocked && quickLaunchAction != null) {
                    val targetAccount = when (quickLaunchAction) {
                        ExpenseWidgetProvider.QUICK_ACTION_ADD_UPI -> AccountType.UPI
                        ExpenseWidgetProvider.QUICK_ACTION_ADD_CASH -> AccountType.CASH
                        else -> null
                    }
                    onConsumeQuickLaunchAction()
                    if (targetAccount != null) {
                        while (mainStack.current != AppRoute.Main) {
                            mainStack.pop()
                        }
                        mainStack.push(
                            AppRoute.AddEditEntry(
                                initialType = TransactionType.DEBIT,
                                initialAccount = targetAccount,
                            ),
                        )
                    }
                }
            }
            IrisPageHost(mainStack) { route ->
                when (route) {
                    is AppRoute.AddEditEntry -> {
                        val existing = route.entryId?.let { controller.getEntryById(it) }
                        AddEditEntryScreen(
                            existingEntry = existing,
                            defaultAccount = uiState.lastUsedAccount,
                            categories = uiState.categories,
                            onBack = { mainStack.pop() },
                            onSuppressAutoLock = { suppressNextAutoLock = it },
                            initialType = route.initialType,
                            initialAccount = route.initialAccount,
                            transactions = uiState.transactions,
                            cashBalancePaise = uiState.balances.cashBalancePaise,
                            onReconcileCashBalance = { actualRaw ->
                                controller.reconcileCashBalance(actualRaw).also { res ->
                                    if (res is SaveEntryResult.Saved) syncState()
                                }
                            },
                            onSettleSplit = { entryId, receiveAccount ->
                                controller.settleSplit(entryId, receiveAccount).also { settled ->
                                    if (settled) syncState()
                                }
                            },
                            onSave = { editingId, type, amountRaw, account, toAccount, categoryId, note, dateTimeMillis, allowNegative, receiptPhotoName, locationName, latitude, longitude, splitOwedRaw ->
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
                                    receiptPhotoName = receiptPhotoName,
                                    locationName = locationName,
                                    latitude = latitude,
                                    longitude = longitude,
                                    splitOwedRaw = splitOwedRaw,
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
                        categories = uiState.categories,
                        onBack = { mainStack.pop() },
                        onAddCategory = { name ->
                            val err = controller.addCategory(name)
                            if (err == null) syncState()
                            err
                        },
                        onRenameCategory = { id, newName ->
                            val err = controller.renameCategory(id, newName)
                            if (err == null) syncState()
                            err
                        },
                        onDeleteCategory = { id ->
                            controller.deleteCategory(id)
                            syncState()
                        },
                    )

                    else -> MainTabsShell(
                        uiState = uiState,
                        hasUpdate = availableUpdate != null,
                        isCheckingOrDownloadingUpdate = isCheckingUpdate ||
                            updateDialogState is AppUpdateDialogState.Downloading,
                        onOpenUpdateCheck = { startUpdateCheck(showResultDialog = true) },
                        isAuthBusy = isAuthBusy,
                        authError = authError,
                        settingsMessage = settingsMessage,
                        isDeletingAll = isDeletingAll,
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
                        onToggleBalancesHidden = {
                            controller.toggleBalancesHidden()
                            syncState()
                        },
                        onUpdateMonthlyBudget = { raw ->
                            val err = controller.setMonthlyBudget(raw)
                            if (err == null) syncState()
                            err
                        },
                        onToggleReminder = ::toggleReminder,
                        onChangeReminderTime = { hour, minute ->
                            controller.setReminderTime(hour, minute)
                            if (controller.state.reminderEnabled) {
                                ReminderScheduler.scheduleDaily(context, hour, minute)
                            }
                            syncState()
                        },
                        onExportCsv = { startDate, endDate ->
                            suppressNextAutoLock = true
                            val csv = CsvExporter.export(
                                transactions = uiState.transactions,
                                allCategoriesIncludingDeleted = uiState.allCategories,
                                startDate = startDate,
                                endDate = endDate,
                            )
                            val ok = CsvShareService.shareCsv(context, csv, startDate, endDate)
                            suppressNextAutoLock = false
                            if (!ok) settingsMessage = "Could not export CSV."
                        },
                        onExportPdf = { startDate, endDate ->
                            suppressNextAutoLock = true
                            val ok = PdfStatementService.exportAndSharePdf(
                                context = context,
                                transactions = uiState.transactions,
                                categories = uiState.allCategories,
                                startDate = startDate,
                                endDate = endDate,
                            )
                            suppressNextAutoLock = false
                            if (!ok) settingsMessage = "Could not export PDF statement."
                        },
                        onToggleAppLock = ::toggleAppLock,
                        onConfirmDeleteAllData = ::deleteAllDataEverywhere,
                        onUndoDelete = {
                            controller.undoLastDelete()
                            syncState()
                        },
                    )
                }
            }
        }

        AppUpdateDialog(
            state = updateDialogState,
            onDismiss = {
                if (updateDialogState is AppUpdateDialogState.Downloading) {
                    updateDownloadJob?.cancel()
                    updateDownloadJob = null
                }
                updateDialogState = AppUpdateDialogState.Hidden
            },
            onStartDownload = { info -> startUpdateDownload(info) },
            onCancelDownload = {
                updateDownloadJob?.cancel()
                updateDownloadJob = null
                updateDialogState = AppUpdateDialogState.Hidden
            },
            onRetryCheck = {
                availableUpdate = null
                startUpdateCheck(showResultDialog = true)
            },
            onOpenInstallPermission = { info, apkFile ->
                pendingInstallTarget = info to apkFile
                suppressNextAutoLock = true
                unknownSourcesLauncher.launch(AppUpdateService.createUnknownSourcesIntent(context))
            },
            onInstallApk = { info, apkFile -> launchApkInstaller(info, apkFile) },
        )

        if (isAppLocked && uiState.appLockEnabled) {
            ExpenseLockScreen(onUnlock = ::triggerUnlockPrompt)
        }
    }
}

@Composable
private fun ExpenseLockScreen(onUnlock: () -> Unit) {
    val colors = IrisTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(IrisTheme.shapes.field)
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            IrisIcon(ExpenseIcons.Lock, null, tint = colors.content, size = 30.dp)
        }
        Spacer(Modifier.height(20.dp))
        IrisText("Expense Tracker is locked", style = IrisTheme.typography.title)
        Spacer(Modifier.height(8.dp))
        IrisText(
            "Verify with your fingerprint or phone PIN to view your balances.",
            style = IrisTheme.typography.bodySmall,
            color = colors.contentSecondary,
        )
        Spacer(Modifier.height(24.dp))
        ExpensePrimaryButton(
            text = "Unlock",
            onClick = onUnlock,
        )
    }
}

@Composable
private fun MainTabsShell(
    uiState: ExpenseUiState,
    hasUpdate: Boolean,
    isCheckingOrDownloadingUpdate: Boolean,
    onOpenUpdateCheck: () -> Unit,
    isAuthBusy: Boolean,
    authError: String?,
    settingsMessage: String?,
    isDeletingAll: Boolean,
    onOpenAddEntry: () -> Unit,
    onEditEntry: (String) -> Unit,
    onOpenCategories: () -> Unit,
    onLoginWithGoogle: () -> Unit,
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onToggleBalancesHidden: () -> Unit,
    onUpdateMonthlyBudget: (String) -> String?,
    onToggleReminder: (Boolean) -> Unit,
    onChangeReminderTime: (Int, Int) -> Unit,
    onExportCsv: (java.time.LocalDate, java.time.LocalDate) -> Unit,
    onExportPdf: (java.time.LocalDate, java.time.LocalDate) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onConfirmDeleteAllData: () -> Unit,
    onUndoDelete: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { MainNavItems.size })
    val selectedIndex = pagerState.currentPage
    val selectedTab = MainTab.entries[selectedIndex]
    var openPendingSplitsSignal by remember { mutableIntStateOf(0) }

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
    val showUndo = uiState.undoDeletedId != null && uiState.undoMessage != null
    val undoBackdrop = rememberBackdrop()

    Box(Modifier.fillMaxSize()) {
        IrisScaffold(
            modifier = if (showUndo) Modifier.backdropSource(undoBackdrop) else Modifier,
            topBar = {
                IrisTopBar(
                    title = selectedTab.label,
                    titleAlpha = { ((currentScrollOffset() - titleStart) / (titleEnd - titleStart)).coerceIn(0f, 1f) },
                    actions = {
                        TopUpdateCornerButton(
                            hasUpdate = hasUpdate,
                            isBusy = isCheckingOrDownloadingUpdate,
                            onClick = onOpenUpdateCheck,
                        )
                    },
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
                            onToggleBalancesHidden = onToggleBalancesHidden,
                            onOpenPendingSplits = {
                                openPendingSplitsSignal++
                                scope.launch {
                                    if (reducedMotion) {
                                        pagerState.scrollToPage(MainTab.History.ordinal)
                                    } else {
                                        pagerState.animateScrollToPage(MainTab.History.ordinal)
                                    }
                                }
                            },
                        )

                        MainTab.History -> HistoryScreen(
                            transactions = uiState.transactions,
                            categories = uiState.categories,
                            allCategories = uiState.allCategories,
                            listState = historyListState,
                            contentPadding = padding,
                            scrollOffset = historyScrollOffset,
                            onEditEntry = onEditEntry,
                            openPendingSplitsSignal = openPendingSplitsSignal,
                        )

                        MainTab.Reports -> ReportsScreen(
                            transactions = uiState.transactions,
                            categories = uiState.allCategories,
                            listState = reportsListState,
                            contentPadding = padding,
                            scrollOffset = reportsScrollOffset,
                            monthlyBudgetPaise = uiState.monthlyBudgetPaise,
                        )

                        MainTab.Settings -> SettingsScreen(
                            authState = uiState.authState,
                            isAuthBusy = isAuthBusy,
                            authError = authError,
                            isSyncing = uiState.isSyncing,
                            lastBackupAtMillis = uiState.lastBackupAtMillis,
                            lastBackupError = uiState.lastBackupError,
                            hasUnsyncedChanges = uiState.hasUnsyncedChanges,
                            reminderEnabled = uiState.reminderEnabled,
                            reminderHour = uiState.reminderHour,
                            reminderMinute = uiState.reminderMinute,
                            monthlyBudgetPaise = uiState.monthlyBudgetPaise,
                            appLockEnabled = uiState.appLockEnabled,
                            settingsMessage = settingsMessage,
                            isDeletingAll = isDeletingAll,
                            listState = settingsListState,
                            contentPadding = padding,
                            scrollOffset = settingsScrollOffset,
                            onLoginWithGoogle = onLoginWithGoogle,
                            onBackupNow = onBackupNow,
                            onLogout = onLogout,
                            onOpenCategories = onOpenCategories,
                            onUpdateMonthlyBudget = onUpdateMonthlyBudget,
                            onToggleReminder = onToggleReminder,
                            onChangeReminderTime = onChangeReminderTime,
                            onExportCsv = onExportCsv,
                            onExportPdf = onExportPdf,
                            onToggleAppLock = onToggleAppLock,
                            onConfirmDeleteAllData = onConfirmDeleteAllData,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showUndo,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalBackdrop provides undoBackdrop) {
                UndoToastPill(
                    message = uiState.undoMessage.orEmpty(),
                    onUndo = onUndoDelete,
                )
            }
        }
    }
}
