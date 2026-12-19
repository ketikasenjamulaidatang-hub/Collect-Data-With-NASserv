package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveWebClientId(context: Context): String? {
    val pkgCandidates = listOf(context.packageName, "com.example").distinct()
    for (pkg in pkgCandidates) {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", pkg)
        if (resId != 0) {
            try {
                val value = context.getString(resId)
                if (value.isNotBlank()) return value
            } catch (_: Exception) {
            }
        }
    }
    return null
}

@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? {
    return try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        null
    }
}

private fun buildSha1MismatchMessage(context: Context): String {
    val sha1 = getAppSigningSha1(context)
    return if (!sha1.isNullOrBlank()) {
        "Login Google ditolak: SHA-1 APK ini belum terdaftar di Firebase.\n" +
            "SHA-1 APK: $sha1\n" +
            "Solusi: Pakai APK dari GitHub Releases, atau tambahkan SHA-1 di atas ke Firebase Console > Project Settings > Your apps."
    } else {
        "Login Google ditolak (SHA-1 APK tidak cocok dengan Firebase). Gunakan APK dari GitHub Releases atau daftarkan SHA-1 keystore di Firebase."
    }
}

private fun isDeveloperSha1Error(msg: String): Boolean {
    return msg.contains("10:") ||
        msg.contains("28444") ||
        msg.contains("Developer", ignoreCase = true) ||
        msg.contains("whitelisted", ignoreCase = true)
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val response = withTimeoutOrNull(2500L) {
                credentialManager.getCredential(activity, request)
            }
            val cred = response?.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            onUnauthenticated()
        } catch (_: GetCredentialException) {
            onUnauthenticated()
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

@Suppress("DEPRECATION")
fun createLegacyGoogleSignInIntent(context: Context): Intent? {
    val activity = context.findActivity() ?: return null
    val clientId = resolveWebClientId(context) ?: return null
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(clientId)
        .requestEmail()
        .build()
    val client = GoogleSignIn.getClient(activity, gso)
    return client.signInIntent
}

@Suppress("DEPRECATION")
fun handleLegacyGoogleSignInResult(
    context: Context,
    data: Intent?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
    scope: CoroutineScope
) {
    scope.launch {
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            if (idToken.isNullOrBlank()) {
                onAuthError("Token Google ID kosong. Pastikan SHA-1 dan default_web_client_id di Firebase sudah benar.")
                return@launch
            }
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            Log.e("Auth", "Legacy GoogleSignIn error code=${e.statusCode}: ${e.message}", e)
            when (e.statusCode) {
                CommonStatusCodes.CANCELED,
                GoogleSignInStatusCodes.SIGN_IN_CANCELLED -> onAuthCancelled()
                CommonStatusCodes.DEVELOPER_ERROR -> onAuthError(buildSha1MismatchMessage(context))
                CommonStatusCodes.NETWORK_ERROR -> onAuthError("Koneksi internet bermasalah saat menghubungi Google. Coba lagi.")
                GoogleSignInStatusCodes.SIGN_IN_FAILED -> onAuthError(
                    "Login Google gagal (12500). Periksa SHA-1 di Firebase Console atau perbarui Google Play Services."
                )
                else -> onAuthError("Login Google gagal (kode ${e.statusCode}): ${e.localizedMessage ?: "Coba akun Gmail lain"}")
            }
        } catch (e: Exception) {
            Log.e("Auth", "Legacy GoogleSignIn unexpected error", e)
            onAuthError(e.localizedMessage ?: "Login Google gagal")
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    onLaunchLegacySignIn: ((Intent) -> Unit)? = null
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Tidak dapat membuka Google Sign-In tanpa konteks Activity")
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError("Konfigurasi default_web_client_id tidak ditemukan. Pastikan app/google-services.json terpasang saat build.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        val startedAt = System.currentTimeMillis()
        try {
            val cred = try {
                credentialManager.getCredential(activity, request).credential
            } catch (primaryErr: GetCredentialException) {
                if (primaryErr is GetCredentialCancellationException) {
                    throw primaryErr
                }
                val primaryMsg = primaryErr.localizedMessage.orEmpty()
                if (isDeveloperSha1Error(primaryMsg)) {
                    throw primaryErr
                }
                // Try GetGoogleIdOption first; if that also fails, fallback to classic GoogleSignInClient below
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                credentialManager.getCredential(activity, fallbackRequest).credential
            }
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipe kredensial tidak didukung")
            }
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = System.currentTimeMillis() - startedAt
            Log.w("Auth", "Google Sign-In cancelled in ${elapsedMs}ms: ${e.message}", e)
            val msg = e.localizedMessage.orEmpty()
            val legacyIntent = createLegacyGoogleSignInIntent(context)
            // If Credential Manager aborted quickly (<1200ms) without user interaction, try classic GoogleSignInClient
            if (elapsedMs < 1200L && onLaunchLegacySignIn != null && legacyIntent != null) {
                Log.i("Auth", "Fast cancellation (${elapsedMs}ms), falling back to classic GoogleSignInClient")
                onLaunchLegacySignIn(legacyIntent)
            } else if (isDeveloperSha1Error(msg)) {
                onAuthError(buildSha1MismatchMessage(context))
            } else {
                onAuthCancelled()
            }
        } catch (e: GetCredentialException) {
            Log.w("Auth", "Credential Manager fallback check: ${e.type} - ${e.message}", e)
            val msg = e.localizedMessage.orEmpty()
            if (isDeveloperSha1Error(msg)) {
                onAuthError(buildSha1MismatchMessage(context))
                return@launch
            }
            val legacyIntent = createLegacyGoogleSignInIntent(context)
            if (onLaunchLegacySignIn != null && legacyIntent != null) {
                Log.i("Auth", "Falling back to classic GoogleSignInClient picker")
                onLaunchLegacySignIn(legacyIntent)
            } else if (e is NoCredentialException) {
                onAuthError("Belum ada akun Gmail aktif di HP ini. Login akun Google di Pengaturan HP / Play Store terlebih dahulu.")
            } else {
                onAuthError("Login Google gagal (${e.type.substringAfterLast('.')}): ${msg.ifBlank { "Periksa koneksi & akun Google perangkat" }}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Login Google gagal")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

object DriveAuthHelper {
    private val DRIVE_SCOPES = listOf(
        Scope("https://www.googleapis.com/auth/drive.file"),
        Scope("https://www.googleapis.com/auth/drive")
    )

    suspend fun requestDriveAccessToken(
        context: Context,
        onNeedsUserConsent: (IntentSenderRequest) -> Unit
    ): String? {
        val activity = context.findActivity() ?: return null
        val authRequest = AuthorizationRequest.builder()
            .setRequestedScopes(DRIVE_SCOPES)
            .build()
        val result = Identity.getAuthorizationClient(activity)
            .authorize(authRequest)
            .await()

        return if (result.hasResolution()) {
            result.pendingIntent?.intentSender?.let { sender ->
                onNeedsUserConsent(IntentSenderRequest.Builder(sender).build())
            }
            null
        } else {
            result.accessToken
        }
    }
}
