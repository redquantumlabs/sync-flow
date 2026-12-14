package com.rql.syncflow.bridge

import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.sync.FolderMonitorManager
import com.rql.syncflow.sync.SyncScheduler
import java.util.concurrent.Executors

class SyncFlowSettingsModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  private val db = SyncFlowDbHelper.getInstance(reactContext)
  private val monitorManager = FolderMonitorManager(reactContext)
  private val executor = Executors.newSingleThreadExecutor()

  override fun getName(): String = "SyncFlowSettings"

  @ReactMethod
  fun getSettings(promise: Promise) {
    executor.execute {
      try {
        promise.resolve(db.getSettings().toWritableMap())
      } catch (ex: Exception) {
        promise.reject("SETTINGS_READ_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun updateSettings(partial: ReadableMap, promise: Promise) {
    executor.execute {
      try {
        val current = db.getSettings()
        val extList = if (partial.hasKey("excludedExtensions")) {
          val arr = partial.getArray("excludedExtensions")
          val out = mutableListOf<String>()
          if (arr != null) {
            for (i in 0 until arr.size()) {
              val item = arr.getString(i)?.trim()?.lowercase()?.trimStart('.')
              if (!item.isNullOrEmpty()) out.add(item)
            }
          }
          out
        } else {
          current.excludedExtensions
        }

        val updated = db.updateSettings(
          current.copy(
            autoSyncEnabled = if (partial.hasKey("autoSyncEnabled")) partial.getBoolean("autoSyncEnabled") else current.autoSyncEnabled,
            wifiOnly = if (partial.hasKey("wifiOnly")) partial.getBoolean("wifiOnly") else current.wifiOnly,
            mobileDataAllowed = if (partial.hasKey("mobileDataAllowed")) partial.getBoolean("mobileDataAllowed") else current.mobileDataAllowed,
            batteryFriendly = if (partial.hasKey("batteryFriendly")) partial.getBoolean("batteryFriendly") else current.batteryFriendly,
            maxRetries = if (partial.hasKey("maxRetries")) partial.getInt("maxRetries") else current.maxRetries,
            retryBackoffBaseSeconds = if (partial.hasKey("retryBackoffBaseSeconds")) partial.getInt("retryBackoffBaseSeconds") else current.retryBackoffBaseSeconds,
            backgroundSyncIntervalMinutes = if (partial.hasKey("backgroundSyncIntervalMinutes")) partial.getInt("backgroundSyncIntervalMinutes") else current.backgroundSyncIntervalMinutes,
            notificationsEnabled = if (partial.hasKey("notificationsEnabled")) partial.getBoolean("notificationsEnabled") else current.notificationsEnabled,
            excludedExtensions = extList,
            maxFileSizeMb = if (partial.hasKey("maxFileSizeMb")) partial.getInt("maxFileSizeMb") else current.maxFileSizeMb,
            includeHiddenFiles = if (partial.hasKey("includeHiddenFiles")) partial.getBoolean("includeHiddenFiles") else current.includeHiddenFiles,
            deleteRemoteOnLocalDelete = if (partial.hasKey("deleteRemoteOnLocalDelete")) partial.getBoolean("deleteRemoteOnLocalDelete") else current.deleteRemoteOnLocalDelete,
            onboardingCompleted = if (partial.hasKey("onboardingCompleted")) partial.getBoolean("onboardingCompleted") else current.onboardingCompleted,
            themeMode = if (partial.hasKey("themeMode")) partial.getString("themeMode") ?: current.themeMode else current.themeMode,
          )
        )

        SyncScheduler.schedulePeriodicScan(reactContext)
        monitorManager.refreshObservers()
        promise.resolve(updated.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("SETTINGS_UPDATE_ERROR", ex.message, ex)
      }
    }
  }
}
