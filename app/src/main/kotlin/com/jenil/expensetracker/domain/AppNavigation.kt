package com.jenil.expensetracker.domain

/** Top-level screens in the bottom floating navigation pill. */
enum class MainTab(val label: String) {
    Home("Home"),
    History("History"),
    Reports("Reports"),
    Settings("Settings"),
}

/**
 * Pure navigation routes kept separate from Compose UI code.
 * Covers all 8 screens defined in Section 4 of the build plan.
 */
sealed interface AppRoute {
    data object Welcome : AppRoute
    data object FirstSetup : AppRoute
    data object Main : AppRoute
    data class AddEditEntry(
        val entryId: String? = null,
        val initialType: TransactionType? = null,
        val initialAccount: AccountType? = null,
    ) : AppRoute
    data object Categories : AppRoute
}
