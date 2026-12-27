package com.rql.syncflow.data

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.WritableArray
import com.facebook.react.bridge.WritableMap

data class DriveAccountRecord(
  val email: String,
  val displayName: String,
  val photoUrl: String?,
  val status: String,
  val lastError: String?,
  val connectedAt: Long?,
  val storageUsedBytes: Long?,
  val storageLimitBytes: Long?,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("email", email)
    putString("displayName", displayName)
    if (photoUrl != null) putString("photoUrl", photoUrl) else putNull("photoUrl")
    putString("status", status)
    if (lastError != null) putString("lastError", lastError) else putNull("lastError")
    if (connectedAt != null) putDouble("connectedAt", connectedAt.toDouble()) else putNull("connectedAt")
    if (storageUsedBytes != null) putDouble("storageUsedBytes", storageUsedBytes.toDouble()) else putNull("storageUsedBytes")
    if (storageLimitBytes != null) putDouble("storageLimitBytes", storageLimitBytes.toDouble()) else putNull("storageLimitBytes")
  }
}

data class LocalFolderRecord(
  val id: String,
  val treeUri: String,
  val displayName: String,
  val readablePath: String,
  val persistedAt: Long,
  val lastScanAt: Long?,
  val fileCount: Int,
  val totalBytes: Long,
  val hasPermission: Boolean,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("id", id)
    putString("treeUri", treeUri)
    putString("displayName", displayName)
    putString("readablePath", readablePath)
    putDouble("persistedAt", persistedAt.toDouble())
    if (lastScanAt != null) putDouble("lastScanAt", lastScanAt.toDouble()) else putNull("lastScanAt")
    putInt("fileCount", fileCount)
    putDouble("totalBytes", totalBytes.toDouble())
    putBoolean("hasPermission", hasPermission)
  }
}

data class DriveFolderRecord(
  val id: String,
  val name: String,
  val parentId: String?,
  val modifiedTime: String?,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("id", id)
    putString("name", name)
    if (parentId != null) putString("parentId", parentId) else putNull("parentId")
    if (modifiedTime != null) putString("modifiedTime", modifiedTime) else putNull("modifiedTime")
  }
}

data class FolderMappingRecord(
  val id: String,
  val localFolderId: String,
  val localUri: String,
  val localName: String,
  val localPath: String,
  val driveFolderId: String,
  val driveFolderName: String,
  val driveFolderPath: String,
  val enabled: Boolean,
  val deleteRemoteOnLocalDelete: Boolean,
  val createdAt: Long,
  val lastSyncedAt: Long?,
  val uploadedCount: Int,
  val pendingCount: Int,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("id", id)
    putString("localFolderId", localFolderId)
    putString("localUri", localUri)
    putString("localName", localName)
    putString("localPath", localPath)
    putString("driveFolderId", driveFolderId)
    putString("driveFolderName", driveFolderName)
    putString("driveFolderPath", driveFolderPath)
    putBoolean("enabled", enabled)
    putBoolean("deleteRemoteOnLocalDelete", deleteRemoteOnLocalDelete)
    putDouble("createdAt", createdAt.toDouble())
    if (lastSyncedAt != null) putDouble("lastSyncedAt", lastSyncedAt.toDouble()) else putNull("lastSyncedAt")
    putInt("uploadedCount", uploadedCount)
    putInt("pendingCount", pendingCount)
  }
}

data class FileSnapshotRecord(
  val id: String,
  val mappingId: String,
  val localUri: String,
  val relativePath: String,
  val fileName: String,
  val fileSize: Long,
  val lastModified: Long,
  val contentHash: String,
  val remoteFileId: String?,
  val remoteParentId: String?,
  val seenAt: Long,
)

data class UploadItemRecord(
  val id: String,
  val mappingId: String,
  val localUri: String,
  val fileName: String,
  val relativePath: String,
  val mimeType: String,
  val fileSize: Long,
  val lastModified: Long,
  val contentHash: String?,
  val sourceFolderName: String,
  val destinationFolderId: String,
  val destinationFolderName: String,
  val destinationPath: String,
  val remoteFileId: String?,
  val resumableSessionUri: String?,
  val status: String,
  val progress: Double,
  val bytesUploaded: Long,
  val errorMessage: String?,
  val errorCode: String?,
  val retryCount: Int,
  val nextRetryAt: Long?,
  val createdAt: Long,
  val updatedAt: Long,
  val uploadedAt: Long?,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("id", id)
    putString("mappingId", mappingId)
    putString("localUri", localUri)
    putString("fileName", fileName)
    putString("relativePath", relativePath)
    putString("mimeType", mimeType)
    putDouble("fileSize", fileSize.toDouble())
    putDouble("lastModified", lastModified.toDouble())
    if (contentHash != null) putString("contentHash", contentHash) else putNull("contentHash")
    putString("sourceFolderName", sourceFolderName)
    putString("destinationFolderId", destinationFolderId)
    putString("destinationFolderName", destinationFolderName)
    putString("destinationPath", destinationPath)
    if (remoteFileId != null) putString("remoteFileId", remoteFileId) else putNull("remoteFileId")
    putString("status", status)
    putDouble("progress", progress)
    putDouble("bytesUploaded", bytesUploaded.toDouble())
    if (errorMessage != null) putString("errorMessage", errorMessage) else putNull("errorMessage")
    if (errorCode != null) putString("errorCode", errorCode) else putNull("errorCode")
    putInt("retryCount", retryCount)
    if (nextRetryAt != null) putDouble("nextRetryAt", nextRetryAt.toDouble()) else putNull("nextRetryAt")
    putDouble("createdAt", createdAt.toDouble())
    putDouble("updatedAt", updatedAt.toDouble())
    if (uploadedAt != null) putDouble("uploadedAt", uploadedAt.toDouble()) else putNull("uploadedAt")
  }
}

data class SyncSettingsRecord(
  val autoSyncEnabled: Boolean = true,
  val wifiOnly: Boolean = true,
  val mobileDataAllowed: Boolean = false,
  val batteryFriendly: Boolean = true,
  val maxRetries: Int = 5,
  val retryBackoffBaseSeconds: Int = 30,
  val backgroundSyncIntervalMinutes: Int = 15,
  val notificationsEnabled: Boolean = true,
  val excludedExtensions: List<String> = listOf("tmp", "part", "crdownload", "lock"),
  val maxFileSizeMb: Int = 512,
  val includeHiddenFiles: Boolean = false,
  val deleteRemoteOnLocalDelete: Boolean = false,
  val onboardingCompleted: Boolean = false,
  val themeMode: String = "system",
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putBoolean("autoSyncEnabled", autoSyncEnabled)
    putBoolean("wifiOnly", wifiOnly)
    putBoolean("mobileDataAllowed", mobileDataAllowed)
    putBoolean("batteryFriendly", batteryFriendly)
    putInt("maxRetries", maxRetries)
    putInt("retryBackoffBaseSeconds", retryBackoffBaseSeconds)
    putInt("backgroundSyncIntervalMinutes", backgroundSyncIntervalMinutes)
    putBoolean("notificationsEnabled", notificationsEnabled)
    val extArr: WritableArray = Arguments.createArray()
    excludedExtensions.forEach { extArr.pushString(it) }
    putArray("excludedExtensions", extArr)
    putInt("maxFileSizeMb", maxFileSizeMb)
    putBoolean("includeHiddenFiles", includeHiddenFiles)
    putBoolean("deleteRemoteOnLocalDelete", deleteRemoteOnLocalDelete)
    putBoolean("onboardingCompleted", onboardingCompleted)
    putString("themeMode", themeMode)
  }
}

data class NetworkStatusRecord(
  val isConnected: Boolean,
  val isWifi: Boolean,
  val isMetered: Boolean,
  val typeLabel: String,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putBoolean("isConnected", isConnected)
    putBoolean("isWifi", isWifi)
    putBoolean("isMetered", isMetered)
    putString("typeLabel", typeLabel)
  }
}

data class DashboardStatsRecord(
  val connectionStatus: String,
  val accountEmail: String?,
  val monitoredFoldersCount: Int,
  val totalUploadedCount: Int,
  val pendingCount: Int,
  val uploadingCount: Int,
  val failedCount: Int,
  val waitingInternetCount: Int,
  val lastSyncAt: Long?,
  val syncState: String,
  val currentFileName: String?,
  val currentProgress: Double,
  val lastError: String?,
) {
  fun toWritableMap(): WritableMap = Arguments.createMap().apply {
    putString("connectionStatus", connectionStatus)
    if (accountEmail != null) putString("accountEmail", accountEmail) else putNull("accountEmail")
    putInt("monitoredFoldersCount", monitoredFoldersCount)
    putInt("totalUploadedCount", totalUploadedCount)
    putInt("pendingCount", pendingCount)
    putInt("uploadingCount", uploadingCount)
    putInt("failedCount", failedCount)
    putInt("waitingInternetCount", waitingInternetCount)
    if (lastSyncAt != null) putDouble("lastSyncAt", lastSyncAt.toDouble()) else putNull("lastSyncAt")
    putString("syncState", syncState)
    if (currentFileName != null) putString("currentFileName", currentFileName) else putNull("currentFileName")
    putDouble("currentProgress", currentProgress)
    if (lastError != null) putString("lastError", lastError) else putNull("lastError")
  }
}
