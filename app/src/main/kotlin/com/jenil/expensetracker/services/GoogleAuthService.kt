package com.jenil.expensetracker.services

import android.accounts.Account
import android.app.Activity
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.jenil.expensetracker.BuildConfig
import com.jenil.expensetracker.domain.DRIVE_APPDATA_SCOPE
import com.jenil.expensetracker.domain.GoogleAuthOutcome
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Handles Google Sign-In via Android Credential Manager plus Drive `appDataFolder` scope
 * authorization via Play Services `AuthorizationClient`.
 * Requests ONLY [DRIVE_APPDATA_SCOPE].
 */
class GoogleAuthService(
    private val serverClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID,
) {
    val isConfigured: Boolean get() = serverClientId.isNotBlank()

    suspend fun signInAndRequestDriveScope(activity: Activity): GoogleAuthOutcome {
        if (!isConfigured) return GoogleAuthOutcome.NotConfigured

        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val email = try {
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                googleCred.email?.takeIf { it.isNotBlank() }
                    ?: return GoogleAuthOutcome.Error("Google account did not return an email address.")
            } else {
                return GoogleAuthOutcome.Error("Unexpected sign-in response. Please try again.")
            }
        } catch (_: GetCredentialCancellationException) {
            return GoogleAuthOutcome.Cancelled
        } catch (_: NoCredentialException) {
            return GoogleAuthOutcome.Error("No Google account available on this device.")
        } catch (e: Exception) {
            return GoogleAuthOutcome.Error(
                e.localizedMessage ?: "Google login failed. Check package name, SHA-1, and Web client ID.",
            )
        }

        return authorizeDriveAppData(activity, email)
    }

    suspend fun authorizeDriveAppData(activity: Activity, email: String): GoogleAuthOutcome {
        val authRequest = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .setAccount(Account(email, "com.google"))
            .build()

        return suspendCancellableCoroutine { continuation ->
            Identity.getAuthorizationClient(activity)
                .authorize(authRequest)
                .addOnSuccessListener { result ->
                    if (!continuation.isActive) return@addOnSuccessListener
                    val pendingIntent = result.pendingIntent
                    if (result.hasResolution() && pendingIntent != null) {
                        continuation.resume(
                            GoogleAuthOutcome.NeedsResolution(
                                email = email,
                                resolutionIntentSender = pendingIntent.intentSender,
                            ),
                        )
                    } else {
                        continuation.resume(
                            GoogleAuthOutcome.SignedIn(
                                email = email,
                                driveAuthorized = true,
                                accessToken = result.accessToken,
                            ),
                        )
                    }
                }
                .addOnFailureListener { e ->
                    if (!continuation.isActive) return@addOnFailureListener
                    continuation.resume(
                        GoogleAuthOutcome.Error(
                            e.localizedMessage ?: "Could not request Google Drive permission.",
                        ),
                    )
                }
        }
    }

    fun handleAuthorizationResult(activity: Activity, email: String, data: Intent?): GoogleAuthOutcome {
        if (data == null) return GoogleAuthOutcome.Cancelled
        return try {
            val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            GoogleAuthOutcome.SignedIn(
                email = email,
                driveAuthorized = true,
                accessToken = result.accessToken,
            )
        } catch (e: Exception) {
            GoogleAuthOutcome.Error(e.localizedMessage ?: "Drive permission failed. Please try again.")
        }
    }

    suspend fun signOut(activity: Activity) {
        runCatching {
            CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
