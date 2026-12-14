package com.rql.syncflow.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.rql.syncflow.data.AuthStore
import com.rql.syncflow.data.DriveAccountRecord
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AuthExpiredException(message: String) : Exception(message)

class GoogleAuthManager(context: Context) {
  private val appContext = context.applicationContext
  private val authStore = AuthStore(appContext)
  private val httpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

  @Volatile
  private var pendingConnectCallback: ((Result<DriveAccountRecord>) -> Unit)? = null

  private val requiredScopes = listOf(
    Scope("https://www.googleapis.com/auth/drive"),
    Scope("email"),
    Scope("profile"),
  )

  private fun buildAuthRequest(): AuthorizationRequest {
    return AuthorizationRequest.builder()
      .setRequestedScopes(requiredScopes)
      .build()
  }

  fun startInteractiveConnect(
    activity: Activity,
    callback: (Result<DriveAccountRecord>) -> Unit,
  ) {
    pendingConnectCallback = callback
    val client = Identity.getAuthorizationClient(activity)
    client.authorize(buildAuthRequest())
      .addOnSuccessListener { result ->
        if (result.hasResolution()) {
          val pendingIntent = result.pendingIntent
          if (pendingIntent == null) {
            deliverConnectResult(
              Result.failure(Exception("Google sign-in resolution was unavailable.")),
            )
            return@addOnSuccessListener
          }
          try {
            activity.startIntentSenderForResult(
              pendingIntent.intentSender,
              REQUEST_CODE_AUTHORIZE,
              null,
              0,
              0,
              0,
            )
          } catch (ex: Exception) {
            deliverConnectResult(
              Result.failure(Exception("Unable to open Google sign-in prompt: ${ex.message}")),
            )
          }
        } else {
          handleAuthorizationResult(result)
        }
      }
      .addOnFailureListener { ex ->
        val friendly = mapGmsError(ex)
        authStore.markAuthError(friendly)
        deliverConnectResult(Result.failure(Exception(friendly)))
      }
  }

  fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    if (requestCode != REQUEST_CODE_AUTHORIZE) return
    if (data != null) {
      try {
        val result = Identity.getAuthorizationClient(appContext)
          .getAuthorizationResultFromIntent(data)
        if (resultCode == Activity.RESULT_OK && !result.accessToken.isNullOrBlank()) {
          handleAuthorizationResult(result)
          return
        }
        Log.w(TAG, "Auth resultCode=$resultCode, hasToken=${!result.accessToken.isNullOrBlank()}, extras=${data.extras?.keySet()}")
      } catch (ex: Exception) {
        Log.e(TAG, "Authorization failed in onActivityResult (resultCode=$resultCode)", ex)
        val friendly = mapGmsError(ex)
        authStore.markAuthError(friendly)
        deliverConnectResult(Result.failure(Exception(friendly)))
        return
      }
    }

    if (resultCode != Activity.RESULT_OK) {
      Log.w(TAG, "Authorization returned resultCode=$resultCode with data=$data")
      val sha1 = getAppSha1Fingerprint()
      val msg = if (data == null) {
        "Google sign-in was cancelled (result=$resultCode). If the consent sheet closed immediately without letting you pick an account, ensure Google Cloud Console has an Android OAuth 2.0 Client ID for ${appContext.packageName} (SHA-1: $sha1) and your Google account is added as a test user."
      } else {
        "Google sign-in did not complete (result=$resultCode). Ensure an Android OAuth 2.0 Client ID is configured for ${appContext.packageName} (SHA-1: $sha1)."
      }
      authStore.markAuthError(msg)
      deliverConnectResult(Result.failure(Exception(msg)))
      return
    }
  }

  private fun handleAuthorizationResult(result: AuthorizationResult) {
    val token = result.accessToken
    if (token.isNullOrBlank()) {
      val msg = "Google did not return a Drive access token."
      authStore.markAuthError(msg)
      deliverConnectResult(Result.failure(Exception(msg)))
      return
    }

    Thread {
      try {
        val profile = fetchUserProfile(token)
        val expiresAt = System.currentTimeMillis() + TOKEN_TTL_MS
        authStore.saveAccount(
          email = profile.email,
          displayName = profile.displayName,
          photoUrl = profile.photoUrl,
          accessToken = token,
          expiresAtMs = expiresAt,
        )
        fetchAndCacheQuota(token)
        val saved = authStore.getAccount()
          ?: throw Exception("Failed to persist Google account state.")
        deliverConnectResult(Result.success(saved))
      } catch (ex: Exception) {
        val msg = ex.message ?: "Failed to verify Google account profile."
        authStore.markAuthError(msg)
        deliverConnectResult(Result.failure(Exception(msg)))
      }
    }.start()
  }

  private fun deliverConnectResult(result: Result<DriveAccountRecord>) {
    val cb = pendingConnectCallback
    pendingConnectCallback = null
    cb?.invoke(result)
  }

  fun getConnectedAccount(): DriveAccountRecord? = authStore.getAccount()

  fun getValidAccessToken(forceRefresh: Boolean = false): String {
    val account = authStore.getAccount()
      ?: throw AuthExpiredException("Google Drive account is not connected.")

    val cached = authStore.getAccessToken()
    val expiresAt = authStore.getTokenExpiresAt()
    if (!forceRefresh && !cached.isNullOrBlank() && System.currentTimeMillis() < expiresAt - 60_000L) {
      return cached
    }

    val latch = CountDownLatch(1)
    var refreshedToken: String? = null
    var error: Exception? = null

    Identity.getAuthorizationClient(appContext)
      .authorize(buildAuthRequest())
      .addOnSuccessListener { result ->
        if (result.hasResolution() || result.accessToken.isNullOrBlank()) {
          error = AuthExpiredException(
            "Google Drive authorization expired. Please reconnect ${account.email}.",
          )
        } else {
          refreshedToken = result.accessToken
        }
        latch.countDown()
      }
      .addOnFailureListener { ex ->
        error = AuthExpiredException(mapGmsError(ex))
        latch.countDown()
      }

    if (!latch.await(25, TimeUnit.SECONDS)) {
      throw AuthExpiredException("Timed out refreshing Google Drive token.")
    }

    val token = refreshedToken
    if (token.isNullOrBlank()) {
      val msg = error?.message ?: "Google Drive session expired."
      authStore.markAuthExpired(msg)
      throw AuthExpiredException(msg)
    }

    authStore.updateToken(token, System.currentTimeMillis() + TOKEN_TTL_MS)
    return token
  }

  fun markSessionExpired(message: String) {
    authStore.markAuthExpired(message)
  }

  fun disconnect() {
    val token = authStore.getAccessToken()
    authStore.clear()
    if (!token.isNullOrBlank()) {
      try {
        val body = FormBody.Builder().add("token", token).build()
        val req = Request.Builder()
          .url("https://oauth2.googleapis.com/revoke")
          .post(body)
          .build()
        httpClient.newCall(req).execute().close()
      } catch (_: Exception) {
        // Best-effort token revocation.
      }
    }
  }

  fun updateCachedQuota(usedBytes: Long, limitBytes: Long) {
    authStore.updateQuota(usedBytes, limitBytes)
  }

  private data class UserProfile(
    val email: String,
    val displayName: String,
    val photoUrl: String?,
  )

  private fun fetchUserProfile(accessToken: String): UserProfile {
    val req = Request.Builder()
      .url("https://www.googleapis.com/oauth2/v2/userinfo")
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    httpClient.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw Exception("Unable to load Google profile (HTTP ${resp.code}).")
      }
      val json = JSONObject(body)
      val email = json.optString("email", "").trim()
      if (email.isEmpty()) {
        throw Exception("Google account did not return an email address.")
      }
      val name = json.optString("name", email).ifBlank { email }
      val picture = json.optString("picture", "").ifBlank { null }
      return UserProfile(email = email, displayName = name, photoUrl = picture)
    }
  }

  private fun fetchAndCacheQuota(accessToken: String) {
    try {
      val req = Request.Builder()
        .url("https://www.googleapis.com/drive/v3/about?fields=storageQuota")
        .header("Authorization", "Bearer $accessToken")
        .get()
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return
        val quota = JSONObject(resp.body?.string().orEmpty()).optJSONObject("storageQuota") ?: return
        val usage = quota.optString("usage", "0").toLongOrNull() ?: 0L
        val limit = quota.optString("limit", "0").toLongOrNull() ?: 0L
        authStore.updateQuota(usage, limit)
      }
    } catch (_: Exception) {
      // Non-fatal metadata fetch.
    }
  }

  private fun mapGmsError(ex: Exception): String {
    if (ex is ApiException) {
      val sha1 = getAppSha1Fingerprint()
      return when (ex.statusCode) {
        10 -> "Google OAuth is not configured for ${appContext.packageName} (SHA-1: $sha1) in Google Cloud Console (DEVELOPER_ERROR)."
        16, 12501 -> "Google sign-in was cancelled (code ${ex.statusCode})."
        12500 -> "Google sign-in failed (code 12500). Ensure Google Cloud OAuth consent screen & SHA-1 ($sha1) for ${appContext.packageName} are configured."
        7 -> "Network error while contacting Google Play Services."
        else -> "Google authentication error (code ${ex.statusCode}): ${ex.localizedMessage ?: "Unknown error"}"
      }
    }
    return ex.localizedMessage ?: "Google authentication failed."
  }

  private fun getAppSha1Fingerprint(): String {
    return try {
      val pm = appContext.packageManager
      val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
      } else {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        info.signatures?.firstOrNull()?.toByteArray()
      } ?: return "unavailable"
      val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
      digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
      "unavailable"
    }
  }

  companion object {
    private const val TAG = "SyncFlowAuth"
    const val REQUEST_CODE_AUTHORIZE = 9101
    private const val TOKEN_TTL_MS = 50 * 60 * 1000L
  }
}
