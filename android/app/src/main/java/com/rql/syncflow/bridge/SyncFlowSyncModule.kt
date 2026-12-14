package com.rql.syncflow.bridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.modules.core.PermissionAwareActivity
import com.facebook.react.modules.core.PermissionListener
import com.rql.syncflow.auth.GoogleAuthManager
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.sync.ConnectivityMonitor
import com.rql.syncflow.sync.SyncEngine
import com.rql.syncflow.sync.SyncEventBus
import com.rql.syncflow.sync.SyncNotificationHelper
import com.rql.syncflow.sync.SyncScheduler
import java.util.concurrent.Executors

class SyncFlowSyncModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  private val db = SyncFlowDbHelper.getInstance(reactContext)
  private val authManager = GoogleAuthManager(reactContext)
  private val connectivity = ConnectivityMonitor(reactContext)
  private val executor = Executors.newCachedThreadPool()

  override fun getName(): String = "SyncFlowSync"

  @ReactMethod
  fun getDashboardStats(promise: Promise) {
    executor.execute {
      try {
        val stats = db.getDashboardStats(authManager.getConnectedAccount())
        promise.resolve(stats.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("STATS_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getUploadActivity(statusFilter: String?, promise: Promise) {
    executor.execute {
      try {
        val items = db.getUploadActivity(statusFilter)
        val arr = Arguments.createArray()
        items.forEach { arr.pushMap(it.toWritableMap()) }
        promise.resolve(arr)
      } catch (ex: Exception) {
        promise.reject("ACTIVITY_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getFailedUploads(promise: Promise) {
    executor.execute {
      try {
        val items = db.getUploadActivity(SyncFlowDbHelper.STATUS_FAILED)
        val arr = Arguments.createArray()
        items.forEach { arr.pushMap(it.toWritableMap()) }
        promise.resolve(arr)
      } catch (ex: Exception) {
        promise.reject("FAILED_UPLOADS_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun syncNow(promise: Promise) {
    executor.execute {
      try {
        val engine = SyncEngine(reactContext)
        engine.runFullSync(manualTrigger = true)
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("SYNC_NOW_ERROR", ex.message ?: "Synchronization failed.", ex)
      }
    }
  }

  @ReactMethod
  fun retryUpload(itemId: String, promise: Promise) {
    executor.execute {
      try {
        db.retryUploadItem(itemId)
        SyncScheduler.enqueueImmediateSync(reactContext, userInitiated = true)
        emitState()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("RETRY_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun retryAllFailed(promise: Promise) {
    executor.execute {
      try {
        db.retryAllFailed()
        SyncScheduler.enqueueImmediateSync(reactContext, userInitiated = true)
        emitState()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("RETRY_ALL_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun removeUploadItem(itemId: String, promise: Promise) {
    executor.execute {
      try {
        db.removeUploadItem(itemId)
        emitState()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("REMOVE_ITEM_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun clearCompletedHistory(promise: Promise) {
    executor.execute {
      try {
        db.clearCompletedHistory()
        emitState()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("CLEAR_HISTORY_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getNetworkStatus(promise: Promise) {
    try {
      promise.resolve(connectivity.getNetworkStatus().toWritableMap())
    } catch (ex: Exception) {
      promise.reject("NETWORK_STATUS_ERROR", ex.message, ex)
    }
  }

  @ReactMethod
  fun ensureNotificationPermission(promise: Promise) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      promise.resolve(true)
      return
    }
    val granted = ContextCompat.checkSelfPermission(
      reactContext,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) {
      promise.resolve(true)
      return
    }
    val activity = reactContext.currentActivity as? PermissionAwareActivity
    if (activity == null) {
      promise.resolve(false)
      return
    }
    activity.requestPermissions(
      arrayOf(Manifest.permission.POST_NOTIFICATIONS),
      REQUEST_CODE_NOTIF,
      PermissionListener { requestCode, _, grantResults ->
        if (requestCode == REQUEST_CODE_NOTIF) {
          val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
          promise.resolve(ok)
          true
        } else {
          false
        }
      },
    )
  }

  @ReactMethod
  fun sendTestNotification(promise: Promise) {
    try {
      SyncNotificationHelper(reactContext).showSummary(
        enabled = true,
        title = "SyncFlow Notifications Active",
        message = "You will receive backup progress, completion summaries, and sync alerts here.",
      )
      promise.resolve(true)
    } catch (ex: Exception) {
      promise.reject("NOTIFICATION_TEST_ERROR", ex.message, ex)
    }
  }

  private fun emitState() {
    val stats = db.getDashboardStats(authManager.getConnectedAccount())
    SyncEventBus.emit(SyncEventBus.EVENT_STATE_CHANGED, stats.toWritableMap())
  }

  companion object {
    private const val REQUEST_CODE_NOTIF = 9103
  }
}
