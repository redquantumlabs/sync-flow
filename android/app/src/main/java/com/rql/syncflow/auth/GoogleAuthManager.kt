package com.rql.syncflow.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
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
    if (resultCode != Activity.RESULT_OK || data == null) {
      deliverConnectResult(
        Result.failure(Exception("Google sign-in was cancelled.")),
      )
      return
    }
    try {
      val result = Identity.getAuthorizationClient(appContext)
        .getAuthorizationResultFromIntent(data)
      handleAuthorizationResult(result)
    } catch (ex: Exception) {
      val friendly = mapGmsError(ex)
      authStore.markAuthError(friendly)
      deliverConnectResult(Result.failure(Exception(friendly)))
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
      return when (ex.statusCode) {
        10 -> "Google OAuth is not configured for this app's package (${appContext.packageName}) and SHA-1 fingerprint in Google Cloud Console (DEVELOPER_ERROR)."
        12501 -> "Google sign-in was cancelled."
        7 -> "Network error while contacting Google Play Services."
        else -> "Google authentication error (code ${ex.statusCode}): ${ex.localizedMessage ?: "Unknown error"}"
      }
    }
    return ex.localizedMessage ?: "Google authentication failed."
  }

  companion object {
    const val REQUEST_CODE_AUTHORIZE = 9101
    private const val TOKEN_TTL_MS = 50 * 60 * 1000L
  }
}
