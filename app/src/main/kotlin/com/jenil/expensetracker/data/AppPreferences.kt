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
    fun getLastBackupAtMillis(): Long?
    fun setLastBackupAtMillis(timestampMillis: Long?)
    fun hasUnsyncedChanges(): Boolean
    fun setHasUnsyncedChanges(unsynced: Boolean)
    fun getLastBackupError(): String?
    fun setLastBackupError(error: String?)
    fun isReminderEnabled(): Boolean
    fun setReminderEnabled(enabled: Boolean)
    fun getReminderHour(): Int
    fun getReminderMinute(): Int
    fun setReminderTime(hour: Int, minute: Int)
    fun isAppLockEnabled(): Boolean
    fun setAppLockEnabled(enabled: Boolean)
    fun isBalancesHidden(): Boolean = false
    fun setBalancesHidden(hidden: Boolean) {}
    fun getMonthlyBudgetPaise(): Long? = null
    fun setMonthlyBudgetPaise(budgetPaise: Long?) {}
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

    override fun getLastBackupAtMillis(): Long? =
        if (prefs.contains(KEY_LAST_BACKUP_AT)) prefs.getLong(KEY_LAST_BACKUP_AT, 0L) else null

    override fun setLastBackupAtMillis(timestampMillis: Long?) {
        prefs.edit().apply {
            if (timestampMillis == null) remove(KEY_LAST_BACKUP_AT) else putLong(KEY_LAST_BACKUP_AT, timestampMillis)
        }.apply()
    }

    override fun hasUnsyncedChanges(): Boolean =
        prefs.getBoolean(KEY_HAS_UNSYNCED_CHANGES, false)

    override fun setHasUnsyncedChanges(unsynced: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_UNSYNCED_CHANGES, unsynced).apply()
    }

    override fun getLastBackupError(): String? =
        prefs.getString(KEY_LAST_BACKUP_ERROR, null)

    override fun setLastBackupError(error: String?) {
        prefs.edit().putString(KEY_LAST_BACKUP_ERROR, error).apply()
    }

    override fun isReminderEnabled(): Boolean =
        prefs.getBoolean(KEY_REMINDER_ENABLED, false)

    override fun setReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
    }

    override fun getReminderHour(): Int =
        prefs.getInt(KEY_REMINDER_HOUR, DEFAULT_REMINDER_HOUR)

    override fun getReminderMinute(): Int =
        prefs.getInt(KEY_REMINDER_MINUTE, DEFAULT_REMINDER_MINUTE)

    override fun setReminderTime(hour: Int, minute: Int) {
        prefs.edit()
            .putInt(KEY_REMINDER_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_REMINDER_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }

    override fun isAppLockEnabled(): Boolean =
        prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)

    override fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
    }

    override fun isBalancesHidden(): Boolean =
        prefs.getBoolean(KEY_BALANCES_HIDDEN, false)

    override fun setBalancesHidden(hidden: Boolean) {
        prefs.edit().putBoolean(KEY_BALANCES_HIDDEN, hidden).apply()
    }

    override fun getMonthlyBudgetPaise(): Long? {
        val value = prefs.getLong(KEY_MONTHLY_BUDGET_PAISE, -1L)
        return if (value > 0L) value else null
    }

    override fun setMonthlyBudgetPaise(budgetPaise: Long?) {
        prefs.edit().apply {
            if (budgetPaise == null || budgetPaise <= 0L) {
                remove(KEY_MONTHLY_BUDGET_PAISE)
            } else {
                putLong(KEY_MONTHLY_BUDGET_PAISE, budgetPaise)
            }
        }.apply()
    }

    private companion object {
        const val PREFS_NAME = "expense_tracker_prefs"
        const val KEY_SETUP_COMPLETED = "setup_completed"
        const val KEY_LAST_USED_ACCOUNT = "last_used_account"
        const val KEY_ACCOUNT_MODE = "account_mode"
        const val KEY_SIGNED_IN_EMAIL = "signed_in_email"
        const val KEY_DRIVE_AUTHORIZED = "drive_authorized"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
        const val KEY_HAS_UNSYNCED_CHANGES = "has_unsynced_changes"
        const val KEY_LAST_BACKUP_ERROR = "last_backup_error"
        const val KEY_REMINDER_ENABLED = "reminder_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        const val KEY_BALANCES_HIDDEN = "balances_hidden"
        const val KEY_MONTHLY_BUDGET_PAISE = "monthly_budget_paise"
        const val DEFAULT_REMINDER_HOUR = 21 // 9:00 PM
        const val DEFAULT_REMINDER_MINUTE = 0
    }
}
