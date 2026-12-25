package com.jenil.expensetracker.data

import android.content.Context
import com.jenil.expensetracker.domain.AccountType

/** Lightweight local preference contract (kept abstract for JVM unit testing). */
interface UserPreferences {
    fun isSetupCompleted(): Boolean
    fun setSetupCompleted(completed: Boolean)
    fun getLastUsedAccount(): AccountType
    fun setLastUsedAccount(account: AccountType)
}

/** `SharedPreferences`-backed implementation of [UserPreferences]. */
class SharedPreferencesUserPreferences(context: Context) : UserPreferences {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isSetupCompleted(): Boolean =
        prefs.getBoolean(KEY_SETUP_COMPLETED, false)

    override fun setSetupCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_SETUP_COMPLETED, completed).apply()
    }

    override fun getLastUsedAccount(): AccountType {
        val raw = prefs.getString(KEY_LAST_USED_ACCOUNT, AccountType.UPI.dbValue) ?: AccountType.UPI.dbValue
        return runCatching { AccountType.fromDbValue(raw) }.getOrDefault(AccountType.UPI)
    }

    override fun setLastUsedAccount(account: AccountType) {
        prefs.edit().putString(KEY_LAST_USED_ACCOUNT, account.dbValue).apply()
    }

    private companion object {
        const val PREFS_NAME = "expense_tracker_prefs"
        const val KEY_SETUP_COMPLETED = "setup_completed"
        const val KEY_LAST_USED_ACCOUNT = "last_used_account"
    }
}
