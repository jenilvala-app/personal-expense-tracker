package com.jenil.expensetracker.domain

/** Only OAuth scope requested by this app: hidden Google Drive app data folder. */
const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

/** Whether the user chose local-only Guest mode or Google account mode. */
enum class AccountMode(val prefValue: String) {
    GUEST("guest"),
    GOOGLE("google");

    companion object {
        fun fromPrefValue(value: String?): AccountMode =
            entries.firstOrNull { it.prefValue == value } ?: GUEST
    }
}

/** Snapshot of current sign-in status. */
data class AuthState(
    val mode: AccountMode = AccountMode.GUEST,
    val email: String? = null,
    val driveAuthorized: Boolean = false,
) {
    val isGuest: Boolean get() = mode != AccountMode.GOOGLE || email.isNullOrBlank()
    val isGoogleSignedIn: Boolean get() = !isGuest
}

/** Result of running Google sign-in + Drive appdata authorization. */
sealed interface GoogleAuthOutcome {
    data class SignedIn(
        val email: String,
        val driveAuthorized: Boolean,
        val accessToken: String? = null,
    ) : GoogleAuthOutcome

    data class NeedsResolution(
        val email: String,
        val resolutionIntentSender: Any,
    ) : GoogleAuthOutcome

    data object Cancelled : GoogleAuthOutcome
    data object NotConfigured : GoogleAuthOutcome
    data class Error(val message: String) : GoogleAuthOutcome
}
