package com.rql.syncflow.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class AuthStore(context: Context) {
  private val appContext = context.applicationContext

  private val prefs: SharedPreferences by lazy {
    val masterKey = MasterKey.Builder(appContext)
      .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
      .build()
    EncryptedSharedPreferences.create(
      appContext,
      PREFS_NAME,
      masterKey,
      EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
      EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
  }

  fun saveAccount(
    email: String,
    displayName: String,
    photoUrl: String?,
    accessToken: String,
    expiresAtMs: Long,
  ) {
    prefs.edit()
      .putString(KEY_EMAIL, email)
      .putString(KEY_DISPLAY_NAME, displayName)
      .putString(KEY_PHOTO_URL, photoUrl)
      .putString(KEY_ACCESS_TOKEN, accessToken)
      .putLong(KEY_EXPIRES_AT, expiresAtMs)
      .putString(KEY_STATUS, STATUS_CONNECTED)
      .putLong(KEY_CONNECTED_AT, System.currentTimeMillis())
      .remove(KEY_LAST_ERROR)
      .apply()
  }

  fun updateToken(accessToken: String, expiresAtMs: Long) {
    prefs.edit()
      .putString(KEY_ACCESS_TOKEN, accessToken)
      .putLong(KEY_EXPIRES_AT, expiresAtMs)
      .putString(KEY_STATUS, STATUS_CONNECTED)
      .remove(KEY_LAST_ERROR)
      .apply()
  }

  fun updateQuota(usedBytes: Long, limitBytes: Long) {
    prefs.edit()
      .putLong(KEY_STORAGE_USED, usedBytes)
      .putLong(KEY_STORAGE_LIMIT, limitBytes)
      .apply()
  }

  fun markAuthExpired(errorMessage: String) {
    prefs.edit()
      .putString(KEY_STATUS, STATUS_EXPIRED)
      .putString(KEY_LAST_ERROR, errorMessage)
      .remove(KEY_ACCESS_TOKEN)
      .apply()
  }

  fun markAuthError(errorMessage: String) {
    prefs.edit()
      .putString(KEY_STATUS, STATUS_ERROR)
      .putString(KEY_LAST_ERROR, errorMessage)
      .apply()
  }

  fun clear() {
    prefs.edit().clear().apply()
  }

  fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

  fun getTokenExpiresAt(): Long = prefs.getLong(KEY_EXPIRES_AT, 0L)

  fun getAccount(): DriveAccountRecord? {
    val email = prefs.getString(KEY_EMAIL, null) ?: return null
    val status = prefs.getString(KEY_STATUS, STATUS_DISCONNECTED) ?: STATUS_DISCONNECTED
    val connectedAtRaw = prefs.getLong(KEY_CONNECTED_AT, 0L)
    val usedRaw = prefs.getLong(KEY_STORAGE_USED, -1L)
    val limitRaw = prefs.getLong(KEY_STORAGE_LIMIT, -1L)
    return DriveAccountRecord(
      email = email,
      displayName = prefs.getString(KEY_DISPLAY_NAME, email) ?: email,
      photoUrl = prefs.getString(KEY_PHOTO_URL, null),
      status = status,
      lastError = prefs.getString(KEY_LAST_ERROR, null),
      connectedAt = if (connectedAtRaw > 0) connectedAtRaw else null,
      storageUsedBytes = if (usedRaw >= 0) usedRaw else null,
      storageLimitBytes = if (limitRaw >= 0) limitRaw else null,
    )
  }

  companion object {
    private const val PREFS_NAME = "syncflow_secure_auth"
    private const val KEY_EMAIL = "email"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_PHOTO_URL = "photo_url"
    private const val KEY_ACCESS_TOKEN = "access_token"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_STATUS = "status"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_CONNECTED_AT = "connected_at"
    private const val KEY_STORAGE_USED = "storage_used"
    private const val KEY_STORAGE_LIMIT = "storage_limit"

    const val STATUS_DISCONNECTED = "disconnected"
    const val STATUS_CONNECTED = "connected"
    const val STATUS_EXPIRED = "expired"
    const val STATUS_ERROR = "error"
  }
}
