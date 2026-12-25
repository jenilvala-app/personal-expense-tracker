package com.jenil.expensetracker.data

import android.content.Context
import com.jenil.expensetracker.domain.AccountMode
import com.jenil.expensetracker.domain.AccountType

/** Lightweight local preference contract (kept abstract for JVM unit testing). */
interface UserPreferences {
    fun isSetupCompleted(): Boolean
    fun setSetupCompleted(completed: Boolean)
    fun getLastUsedAccount(): AccountType
    fun setLastUsedAccount(account: AccountType)
    fun getAccountMode(): AccountMode
    fun setAccountMode(mode: AccountMode)
    fun getSignedInEmail(): String?
    fun setSignedInEmail(email: String?)
    fun isDriveAuthorized(): Boolean
    fun setDriveAuthorized(authorized: Boolean)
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

    override fun getAccountMode(): AccountMode =
        AccountMode.fromPrefValue(prefs.getString(KEY_ACCOUNT_MODE, AccountMode.GUEST.prefValue))

    override fun setAccountMode(mode: AccountMode) {
        prefs.edit().putString(KEY_ACCOUNT_MODE, mode.prefValue).apply()
    }

    override fun getSignedInEmail(): String? =
        prefs.getString(KEY_SIGNED_IN_EMAIL, null)

    override fun setSignedInEmail(email: String?) {
        prefs.edit().putString(KEY_SIGNED_IN_EMAIL, email).apply()
    }

    override fun isDriveAuthorized(): Boolean =
        prefs.getBoolean(KEY_DRIVE_AUTHORIZED, false)

    override fun setDriveAuthorized(authorized: Boolean) {
        prefs.edit().putBoolean(KEY_DRIVE_AUTHORIZED, authorized).apply()
    }

    private companion object {
        const val PREFS_NAME = "expense_tracker_prefs"
        const val KEY_SETUP_COMPLETED = "setup_completed"
        const val KEY_LAST_USED_ACCOUNT = "last_used_account"
        const val KEY_ACCOUNT_MODE = "account_mode"
        const val KEY_SIGNED_IN_EMAIL = "signed_in_email"
        const val KEY_DRIVE_AUTHORIZED = "drive_authorized"
    }
}
