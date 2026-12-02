package com.example.data.service

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest

data class SignedInGoogleAccount(
  val email: String,
  val displayName: String,
  val photoUrl: String,
  val idToken: String,
)

data class SigningFingerprints(
  val sha1: String,
  val sha256: String,
)

/**
 * 1-Tap Native Android Google Account Picker via Jetpack Credential Manager
 * plus live PackageManager SHA-1/SHA-256 certificate inspection.
 */
object GoogleAccountSyncHelper {

  suspend fun signInWithGoogle(
    activityContext: Context,
    webClientId: String,
  ): Result<SignedInGoogleAccount> {
    val cleanClientId = webClientId.trim()
    if (cleanClientId.isEmpty()) {
      return Result.failure(
        IllegalStateException(
          "Add your Google Web Client ID below (using the Signing SHA-1 shown here) to activate 1-Tap Google Sign-In."
        )
      )
    }

    return try {
      val credentialManager = CredentialManager.create(activityContext)
      val googleIdOption = GetGoogleIdOption.Builder()
        .setServerClientId(cleanClientId)
        .setFilterByAuthorizedAccounts(false)
        .setAutoSelectEnabled(false)
        .build()

      val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

      val response = credentialManager.getCredential(
        context = activityContext,
        request = request,
      )

      val credential = response.credential
      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val tokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        Result.success(
          SignedInGoogleAccount(
            email = tokenCredential.id,
            displayName = tokenCredential.displayName ?: tokenCredential.id.substringBefore("@"),
            photoUrl = tokenCredential.profilePictureUri?.toString().orEmpty(),
            idToken = tokenCredential.idToken,
          )
        )
      } else {
        Result.failure(IllegalStateException("Unexpected credential type returned by Google."))
      }
    } catch (_: GetCredentialCancellationException) {
      Result.failure(IllegalStateException("Google Sign-In was canceled."))
    } catch (_: NoCredentialException) {
      Result.failure(
        IllegalStateException(
          "No eligible Google account found on this device. Verify your SHA-1 & Web Client ID in Google Cloud Console."
        )
      )
    } catch (e: GetCredentialException) {
      Result.failure(
        IllegalStateException(
          e.errorMessage?.toString()
            ?: e.message
            ?: "Google Sign-In failed. Check your Google Cloud OAuth Web Client ID and SHA-1."
        )
      )
    } catch (e: Throwable) {
      Result.failure(IllegalStateException(e.message ?: "Google Sign-In could not start."))
    }
  }

  suspend fun signOut(context: Context) {
    runCatching {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
  }

  @Suppress("DEPRECATION")
  fun readSigningFingerprints(context: Context): SigningFingerprints {
    val certBytes = runCatching {
      val pm = context.packageManager
      val pkg = context.packageName
      val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo
        if (signingInfo == null) null
        else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
        else signingInfo.signingCertificateHistory
      } else {
        pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
      }
      signatures?.firstOrNull()?.toByteArray()
    }.getOrNull()

    if (certBytes == null) {
      return SigningFingerprints(sha1 = "Unavailable", sha256 = "Unavailable")
    }

    fun digestHex(algorithm: String): String =
      MessageDigest.getInstance(algorithm)
        .digest(certBytes)
        .joinToString(":") { "%02X".format(it) }

    return SigningFingerprints(
      sha1 = digestHex("SHA-1"),
      sha256 = digestHex("SHA-256"),
    )
  }
}
