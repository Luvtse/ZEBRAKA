package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "GoogleAuth"

/**
 * Unwraps nested ContextWrappers safely to obtain the hosting Activity required by
 * Jetpack Credential Manager.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

sealed interface AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult
    data object Cancelled : AuthResult
    data object NoCredentials : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Google Sign-In helper powered exclusively by Jetpack Credential Manager + Firebase Auth.
 * Each GetCredentialRequest carries strictly one credential option for API 36 responsiveness.
 */
class GoogleAuthHelper(
    private val context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)

    private fun serverClientId(): String =
        appContext.getString(R.string.default_web_client_id)

    /**
     * Attempts silent auto sign-in for returning users using GetGoogleIdOption in its own
     * dedicated request. Returns null when no authorized account is immediately available.
     */
    suspend fun attemptAutoSignIn(activityContext: Context): FirebaseUser? {
        val activity = activityContext.findActivity() ?: return null
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId())
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity,
            )
            val user = exchangeCredentialForFirebaseUser(response)
            user
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google account available for silent sign-in.")
            null
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google sign-in cancelled.", e)
            null
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Silent Google sign-in failed: ${e.message}")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected silent sign-in failure", e)
            null
        }
    }

    /**
     * Launches the interactive Google Sign-In sheet using GetSignInWithGoogleOption in its
     * own dedicated request.
     */
    suspend fun signInWithGoogle(activityContext: Context): AuthResult {
        val activity = activityContext.findActivity()
            ?: return AuthResult.Error("Unable to open sign-in screen.")
        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId())
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity,
            )
            val user = exchangeCredentialForFirebaseUser(response)
                ?: return AuthResult.Error("Could not complete Google authentication.")
            AuthResult.Success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Interactive Google sign-in was cancelled by user or config mismatch.", e)
            AuthResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials found on device.", e)
            AuthResult.NoCredentials
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error during Google sign-in", e)
            AuthResult.Error(e.errorMessage?.toString() ?: "Google sign-in failed.")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google sign-in failed", e)
            AuthResult.Error(e.localizedMessage ?: "Google sign-in failed.")
        }
    }

    private suspend fun exchangeCredentialForFirebaseUser(
        response: GetCredentialResponse,
    ): FirebaseUser? {
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(
                googleTokenCredential.idToken,
                null,
            )
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            return authResult.user
        }
        return null
    }

    /**
     * Clears Credential Manager state and signs out from Firebase Auth atomically under
     * NonCancellable so coroutine teardown cannot skip sign-out cleanup.
     */
    suspend fun signOut() {
        withContext(NonCancellable) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { error ->
                Log.w(TAG, "Failed to clear credential state during sign-out", error)
            }
            auth.signOut()
        }
    }
}
