package com.rql.syncflow.bridge

import android.app.Activity
import android.content.Intent
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.sync.FolderMonitorManager
import com.rql.syncflow.sync.SafScanner
import com.rql.syncflow.sync.SyncScheduler
import java.util.concurrent.Executors

class SyncFlowFolderModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  private val db = SyncFlowDbHelper.getInstance(reactContext)
  private val scanner = SafScanner(reactContext)
  private val monitorManager = FolderMonitorManager(reactContext)
  private val executor = Executors.newSingleThreadExecutor()

  @Volatile
  private var pendingPickPromise: Promise? = null

  private val activityListener = object : BaseActivityEventListener() {
    override fun onActivityResult(
      activity: Activity,
      requestCode: Int,
      resultCode: Int,
      data: Intent?,
    ) {
      if (requestCode != REQUEST_CODE_PICK_FOLDER) return
      val promise = pendingPickPromise ?: return
      pendingPickPromise = null

      if (resultCode != Activity.RESULT_OK || data?.data == null) {
        promise.resolve(null)
        return
      }

      val treeUri = data.data!!
      val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
        (data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

      try {
        reactContext.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      } catch (_: SecurityException) {
        try {
          reactContext.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (ex: Exception) {
          promise.reject("PERMISSION_ERROR", "Unable to persist folder access permission.", ex)
          return
        }
      }

      executor.execute {
        try {
          val uriStr = treeUri.toString()
          val settings = db.getSettings()
          val stats = scanner.inspectFolderStats(uriStr, settings)
          val displayName = scanner.extractDisplayName(uriStr)
          val readablePath = scanner.formatReadablePath(uriStr)
          val saved = db.upsertLocalFolder(
            treeUri = uriStr,
            displayName = displayName,
            readablePath = readablePath,
            fileCount = stats.fileCount,
            totalBytes = stats.totalBytes,
          )
          monitorManager.refreshObservers()
          promise.resolve(saved.toWritableMap())
        } catch (ex: Exception) {
          promise.reject("FOLDER_SAVE_ERROR", ex.message, ex)
        }
      }
    }
  }

  init {
    reactContext.addActivityEventListener(activityListener)
  }

  override fun getName(): String = "SyncFlowFolders"

  @ReactMethod
  fun pickLocalFolder(promise: Promise) {
    val activity = reactContext.currentActivity
    if (activity == null) {
      promise.reject("NO_ACTIVITY", "Current Android activity is unavailable.")
      return
    }
    pendingPickPromise = promise
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
      addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
          Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
          Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
      )
    }
    try {
      activity.startActivityForResult(intent, REQUEST_CODE_PICK_FOLDER)
    } catch (ex: Exception) {
      pendingPickPromise = null
      promise.reject("PICKER_ERROR", "Unable to launch Android folder picker: ${ex.message}", ex)
    }
  }

  @ReactMethod
  fun getLocalFolders(promise: Promise) {
    executor.execute {
      try {
        val folders = db.getLocalFolders { uri -> scanner.hasPersistedReadPermission(uri) }
        val arr = Arguments.createArray()
        folders.forEach { arr.pushMap(it.toWritableMap()) }
        promise.resolve(arr)
      } catch (ex: Exception) {
        promise.reject("FOLDER_LIST_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun removeLocalFolder(folderId: String, promise: Promise) {
    executor.execute {
      try {
        db.removeLocalFolder(folderId)
        monitorManager.refreshObservers()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("FOLDER_REMOVE_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun getFolderMappings(promise: Promise) {
    executor.execute {
      try {
        val list = db.getFolderMappings()
        val arr = Arguments.createArray()
        list.forEach { arr.pushMap(it.toWritableMap()) }
        promise.resolve(arr)
      } catch (ex: Exception) {
        promise.reject("MAPPING_LIST_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun saveFolderMapping(input: ReadableMap, promise: Promise) {
    executor.execute {
      try {
        val saved = db.saveFolderMapping(
          localFolderId = input.getString("localFolderId")
            ?: throw IllegalArgumentException("Missing localFolderId"),
          driveFolderId = input.getString("driveFolderId")
            ?: throw IllegalArgumentException("Missing driveFolderId"),
          driveFolderName = input.getString("driveFolderName")
            ?: throw IllegalArgumentException("Missing driveFolderName"),
          driveFolderPath = input.getString("driveFolderPath") ?: "My Drive",
          enabled = if (input.hasKey("enabled")) input.getBoolean("enabled") else true,
        )
        monitorManager.refreshObservers()
        val settings = db.getSettings()
        if (settings.autoSyncEnabled && saved.enabled) {
          SyncScheduler.schedulePeriodicScan(reactContext)
          SyncScheduler.enqueueImmediateSync(reactContext)
        }
        promise.resolve(saved.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("MAPPING_SAVE_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun toggleFolderMapping(mappingId: String, enabled: Boolean, promise: Promise) {
    executor.execute {
      try {
        val updated = db.toggleFolderMapping(mappingId, enabled)
          ?: throw IllegalStateException("Folder mapping not found.")
        monitorManager.refreshObservers()
        if (enabled && db.getSettings().autoSyncEnabled) {
          SyncScheduler.enqueueImmediateSync(reactContext)
        }
        promise.resolve(updated.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("MAPPING_TOGGLE_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun setMappingDeleteBehavior(mappingId: String, enabled: Boolean, promise: Promise) {
    executor.execute {
      try {
        val updated = db.setFolderMappingDeleteBehavior(mappingId, enabled)
          ?: throw IllegalStateException("Folder mapping not found.")
        promise.resolve(updated.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("MAPPING_DELETE_BEHAVIOR_ERROR", ex.message, ex)
      }
    }
  }

  @ReactMethod
  fun removeFolderMapping(mappingId: String, promise: Promise) {
    executor.execute {
      try {
        db.removeFolderMapping(mappingId)
        monitorManager.refreshObservers()
        promise.resolve(null)
      } catch (ex: Exception) {
        promise.reject("MAPPING_REMOVE_ERROR", ex.message, ex)
      }
    }
  }

  companion object {
    private const val REQUEST_CODE_PICK_FOLDER = 9102
  }
}
