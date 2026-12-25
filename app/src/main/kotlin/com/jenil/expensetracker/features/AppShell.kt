package com.jenil.expensetracker.features

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jenil.expensetracker.domain.AppRoute
import com.jenil.expensetracker.domain.MainTab
import com.jenil.expensetracker.features.categories.CategoriesScreen
import com.jenil.expensetracker.features.entry.AddEditEntryScreen
import com.jenil.expensetracker.features.history.HistoryScreen
import com.jenil.expensetracker.features.home.HomeScreen
import com.jenil.expensetracker.features.reports.ReportsScreen
import com.jenil.expensetracker.features.settings.SettingsScreen
import com.jenil.expensetracker.features.setup.FirstSetupScreen
import com.jenil.expensetracker.features.welcome.WelcomeScreen
import com.jenil.expensetracker.ui.components.ExpensePlusButton
import com.jenil.expensetracker.ui.theme.ExpenseIcons
import dev.irisui.core.IrisIcons
import dev.irisui.navigation.IrisBottomNavPill
import dev.irisui.navigation.IrisPageHost
import dev.irisui.navigation.IrisScaffold
import dev.irisui.navigation.IrisTopBar
import dev.irisui.navigation.NavItem
import dev.irisui.navigation.rememberPageStack
import dev.irisui.navigation.titleScrollOffset

private val MainNavItems = listOf(
    NavItem(MainTab.Home.label, IrisIcons.Home, IrisIcons.HomeFilled),
    NavItem(MainTab.History.label, ExpenseIcons.History, ExpenseIcons.HistoryFilled),
    NavItem(MainTab.Reports.label, ExpenseIcons.Reports, ExpenseIcons.ReportsFilled),
    NavItem(MainTab.Settings.label, ExpenseIcons.Settings, ExpenseIcons.SettingsFilled),
)

/**
 * Top-level navigation shell connecting all 8 screens with ColorOS 17
 * critically-damped push/pop transitions and edge back-swipe support.
 */
@Composable
fun AppShell() {
    val stack = rememberPageStack<AppRoute>(AppRoute.Welcome)

    IrisPageHost(stack) { route ->
        when (route) {
            AppRoute.Welcome -> WelcomeScreen(
                onContinueWithGoogle = { stack.push(AppRoute.FirstSetup) },
                onUseAsGuest = { stack.push(AppRoute.FirstSetup) },
            )

            AppRoute.FirstSetup -> FirstSetupScreen(
                onBack = { stack.pop() },
                onContinue = { stack.push(AppRoute.Main) },
            )

            AppRoute.Main -> MainTabsShell(
                onOpenAddEntry = { stack.push(AppRoute.AddEditEntry()) },
                onOpenCategories = { stack.push(AppRoute.Categories) },
            )

            is AppRoute.AddEditEntry -> AddEditEntryScreen(
                isEditing = route.entryId != null,
                onBack = { stack.pop() },
            )

            AppRoute.Categories -> CategoriesScreen(
                onBack = { stack.pop() },
            )
        }
    }
}

@Composable
private fun MainTabsShell(
    onOpenAddEntry: () -> Unit,
    onOpenCategories: () -> Unit,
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
                listState = homeListState,
                contentPadding = padding,
                scrollOffset = currentScrollOffset,
                onOpenAddEntry = onOpenAddEntry,
            )

            MainTab.History -> HistoryScreen(
                listState = historyListState,
                contentPadding = padding,
                scrollOffset = currentScrollOffset,
            )

            MainTab.Reports -> ReportsScreen(
                listState = reportsListState,
                contentPadding = padding,
                scrollOffset = currentScrollOffset,
            )

            MainTab.Settings -> SettingsScreen(
                listState = settingsListState,
                contentPadding = padding,
                scrollOffset = currentScrollOffset,
                onOpenCategories = onOpenCategories,
            )
        }
    }
}
