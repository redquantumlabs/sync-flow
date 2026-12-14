package com.rql.syncflow.bridge

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.rql.syncflow.BuildConfig
import com.rql.syncflow.R
import com.rql.syncflow.auth.GoogleAuthManager
import com.rql.syncflow.sync.SyncEventBus
import com.rql.syncflow.sync.SyncScheduler
import java.util.concurrent.Executors

class SyncFlowAuthModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  private val authManager = GoogleAuthManager(reactContext)
  private val executor = Executors.newSingleThreadExecutor()

  private val activityListener = object : BaseActivityEventListener() {
    override fun onActivityResult(
      activity: Activity,
      requestCode: Int,
      resultCode: Int,
      data: Intent?,
    ) {
      authManager.onActivityResult(activity, requestCode, resultCode, data)
    }
  }

  init {
    SyncEventBus.attach(reactContext)
    reactContext.addActivityEventListener(activityListener)
  }

  override fun getName(): String = "SyncFlowAuth"

  @ReactMethod
  fun connectGoogleAccount(promise: Promise) {
    val activity = reactContext.currentActivity
    if (activity == null) {
      promise.reject("NO_ACTIVITY", "Current Android activity is unavailable.")
      return
    }
    authManager.startInteractiveConnect(activity) { result ->
      result.onSuccess { account ->
        SyncEventBus.emit(SyncEventBus.EVENT_AUTH_CHANGED, account.toWritableMap())
        SyncScheduler.schedulePeriodicScan(reactContext)
        promise.resolve(account.toWritableMap())
      }.onFailure { err ->
        promise.reject("AUTH_FAILED", err.message ?: "Google Drive authentication failed.")
      }
    }
  }

  @ReactMethod
  fun disconnectGoogleAccount(promise: Promise) {
    executor.execute {
      try {
        authManager.disconnect()
        SyncScheduler.cancelAll(reactContext)
        SyncEventBus.emit(SyncEventBus.EVENT_AUTH_CHANGED, null)
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("DISCONNECT_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getConnectedAccount(promise: Promise) {
    executor.execute {
      try {
        val account = authManager.getConnectedAccount()
        promise.resolve(account?.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("ACCOUNT_READ_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun refreshTokenIfNeeded(promise: Promise) {
    executor.execute {
      try {
        authManager.getValidAccessToken(forceRefresh = false)
        val account = authManager.getConnectedAccount()
        SyncEventBus.emit(SyncEventBus.EVENT_AUTH_CHANGED, account?.toWritableMap())
        promise.resolve(account?.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("TOKEN_REFRESH_FAILED", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getAppBuildInfo(promise: Promise) {
    try {
      val pm = reactContext.packageManager
      val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(reactContext.packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(reactContext.packageName, 0)
      }
      val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.longVersionCode.toInt()
      } else {
        @Suppress("DEPRECATION")
        pkgInfo.versionCode
      }
      val map = Arguments.createMap().apply {
        putString("appName", reactContext.getString(R.string.app_name))
        putString("packageName", reactContext.packageName)
        putString("versionName", pkgInfo.versionName ?: "1.0")
        putInt("versionCode", versionCode)
        putBoolean("isDebug", BuildConfig.DEBUG)
      }
      promise.resolve(map)
    } catch (ex: Exception) {
      promise.reject("BUILD_INFO_ERROR", ex.message, ex)
    }
  }
}
