package com.rql.syncflow.bridge

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.rql.syncflow.auth.GoogleAuthManager
import com.rql.syncflow.drive.DriveApiException
import com.rql.syncflow.drive.GoogleDriveClient
import com.rql.syncflow.sync.SyncEventBus
import java.util.concurrent.Executors

class SyncFlowDriveModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  private val authManager = GoogleAuthManager(reactContext)
  private val driveClient = GoogleDriveClient(reactContext)
  private val executor = Executors.newCachedThreadPool()

  override fun getName(): String = "SyncFlowDrive"

  @ReactMethod
  fun listFolders(parentId: String?, promise: Promise) {
    executor.execute {
      try {
        val folders = withValidToken { token ->
          driveClient.listFolders(token, parentId)
        }
        val arr = Arguments.createArray()
        folders.forEach { arr.pushMap(it.toWritableMap()) }
        promise.resolve(arr)
      } catch (ex: Exception) {
        promise.reject("DRIVE_LIST_ERROR", ex.message ?: "Unable to list Google Drive folders.", ex)
      }
    }
  }

  @ReactMethod
  fun createFolder(name: String, parentId: String?, promise: Promise) {
    executor.execute {
      try {
        val created = withValidToken { token ->
          driveClient.createFolder(token, name, parentId)
        }
        promise.resolve(created.toWritableMap())
      } catch (ex: Exception) {
        promise.reject("DRIVE_CREATE_ERROR", ex.message ?: "Unable to create Google Drive folder.", ex)
      }
    }
  }

  @ReactMethod
  fun getStorageQuota(promise: Promise) {
    executor.execute {
      try {
        val (used, limit) = withValidToken { token ->
          driveClient.getStorageQuota(token)
        }
        authManager.updateCachedQuota(used, limit)
        SyncEventBus.emit(
          SyncEventBus.EVENT_AUTH_CHANGED,
          authManager.getConnectedAccount()?.toWritableMap(),
        )
        val map = Arguments.createMap().apply {
          putDouble("usedBytes", used.toDouble())
          putDouble("limitBytes", limit.toDouble())
        }
        promise.resolve(map)
      } catch (ex: Exception) {
        promise.reject("DRIVE_QUOTA_ERROR", ex.message ?: "Unable to read storage quota.", ex)
      }
    }
  }

  private fun <T> withValidToken(block: (String) -> T): T {
    val token = authManager.getValidAccessToken(forceRefresh = false)
    return try {
      block(token)
    } catch (ex: DriveApiException) {
      if (ex.isAuthExpired) {
        val refreshed = authManager.getValidAccessToken(forceRefresh = true)
        block(refreshed)
      } else {
        throw ex
      }
    }
  }
}
