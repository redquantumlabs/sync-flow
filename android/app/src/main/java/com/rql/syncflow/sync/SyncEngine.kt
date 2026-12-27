package com.rql.syncflow.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.rql.syncflow.auth.AuthExpiredException
import com.rql.syncflow.auth.GoogleAuthManager
import com.rql.syncflow.data.FileSnapshotRecord
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.drive.DriveApiException
import com.rql.syncflow.drive.GoogleDriveClient
import java.io.IOException
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.min
import kotlin.math.pow

class SyncEngine(context: Context) {
  private val appContext = context.applicationContext
  private val db = SyncFlowDbHelper.getInstance(appContext)
  private val authManager = GoogleAuthManager(appContext)
  private val driveClient = GoogleDriveClient(appContext)
  private val scanner = SafScanner(appContext)
  private val connectivity = ConnectivityMonitor(appContext)
  private val notifications = SyncNotificationHelper(appContext)

  fun scanFoldersOnly(): Int {
    val settings = db.getSettings()
    val mappings = db.getFolderMappings().filter { it.enabled }
    var totalQueued = 0

    for (mapping in mappings) {
      if (!scanner.hasPersistedReadPermission(mapping.localUri)) continue
      val scan = scanner.scanAndQueueMapping(mapping, settings)
      val shouldDeleteRemote =
        settings.deleteRemoteOnLocalDelete || mapping.deleteRemoteOnLocalDelete
      totalQueued += scan.queuedCount + scan.renamedItems.size
      if (shouldDeleteRemote) {
        totalQueued += scan.deletedSnapshots.size
      } else {
        for (deleted in scan.deletedSnapshots) {
          db.deleteSnapshot(deleted.id)
        }
      }
    }
    emitState()
    return totalQueued
  }

  fun runFullSync(
    manualTrigger: Boolean,
    onProgressUpdate: ((fileName: String, percent: Int) -> Unit)? = null,
  ): Boolean {
    if (!engineLock.tryLock()) {
      return true
    }

    try {
      val settings = db.getSettings()
      if (!manualTrigger && !settings.autoSyncEnabled) {
        return true
      }

      val account = authManager.getConnectedAccount()
      if (account == null) {
        db.updateRuntimeState("IDLE", lastError = null)
        emitState()
        return true
      }

      val mappings = db.getFolderMappings().filter { it.enabled }
      if (mappings.isEmpty()) {
        db.updateRuntimeState("IDLE", lastError = null)
        emitState()
        return true
      }

      // 1. Scan all enabled local folders first so offline changes are queued immediately.
      db.updateRuntimeState("SCANNING")
      if (manualTrigger) {
        notifications.updateScanning(settings.notificationsEnabled)
      }
      emitState()

      val pendingRenames = mutableListOf<Pair<FileSnapshotRecord, ScannedSafFile>>()
      val pendingDeletes = mutableListOf<FileSnapshotRecord>()
      var permissionError: String? = null

      for (mapping in mappings) {
        if (!scanner.hasPersistedReadPermission(mapping.localUri)) {
          permissionError = "Storage access permission lost for ${mapping.localName}. Re-select the folder."
          continue
        }
        val scan = scanner.scanAndQueueMapping(mapping, settings)
        pendingRenames.addAll(scan.renamedItems)
        pendingDeletes.addAll(scan.deletedSnapshots)
      }

      // 2. Check network eligibility before contacting Drive.
      val netStatus = connectivity.getNetworkStatus()
      if (!connectivity.canUploadOnCurrentNetwork(settings, netStatus)) {
        db.markAllWaitingForInternet()
        val offlineMsg = if (!netStatus.isConnected) {
          "Waiting for internet connection."
        } else {
          "Waiting for Wi-Fi (Wi-Fi-only mode enabled)."
        }
        db.updateRuntimeState("PAUSED_OFFLINE", lastError = offlineMsg)
        if (manualTrigger) {
          notifications.showSummary(
            settings.notificationsEnabled,
            "SyncFlow Paused",
            offlineMsg,
          )
        }
        emitState()
        return true
      }

      // 3. Acquire valid Google OAuth token.
      var token = try {
        authManager.getValidAccessToken(forceRefresh = false)
      } catch (ex: AuthExpiredException) {
        db.updateRuntimeState("AUTH_EXPIRED", lastError = ex.message)
        notifications.showAlert(
          settings.notificationsEnabled,
          "Reconnect Google Drive",
          ex.message ?: "Your Google Drive authorization expired.",
        )
        SyncEventBus.emit(
          SyncEventBus.EVENT_AUTH_CHANGED,
          authManager.getConnectedAccount()?.toWritableMap(),
        )
        emitState()
        return false
      }

      // 4. Process renames and explicit remote deletions (if enabled).
      val subfolderCache = mutableMapOf<String, String>()
      var uploadedInRun = 0
      var lastUploadedName: String? = null

      for ((oldSnap, newFile) in pendingRenames) {
        val remoteId = oldSnap.remoteFileId
        val mapping = db.getFolderMappingById(oldSnap.mappingId) ?: continue
        if (remoteId.isNullOrBlank()) {
          db.deleteSnapshot(oldSnap.id)
          db.enqueueOrUpdateUpload(
            mappingId = mapping.id,
            localUri = newFile.localUri,
            fileName = newFile.fileName,
            relativePath = newFile.relativePath,
            mimeType = newFile.mimeType,
            fileSize = newFile.fileSize,
            lastModified = newFile.lastModified,
            contentHash = oldSnap.contentHash,
            sourceFolderName = mapping.localName,
            destinationFolderId = mapping.driveFolderId,
            destinationFolderName = mapping.driveFolderName,
            destinationPath = buildDestPath(mapping.driveFolderPath, newFile.relativePath),
            remoteFileId = null,
            status = SyncFlowDbHelper.STATUS_PENDING,
          )
          continue
        }

        try {
          val targetParentId = executeUploadWithAuthRetry(
            initialToken = token,
            onTokenRefreshed = { token = it },
          ) { activeToken ->
            val resolvedParent = resolveTargetFolderId(
              token = activeToken,
              rootDriveFolderId = mapping.driveFolderId,
              relativePath = newFile.relativePath,
              cache = subfolderCache,
            )
            if (oldSnap.fileName != newFile.fileName || oldSnap.remoteParentId != resolvedParent) {
              driveClient.moveAndRenameRemoteFile(
                accessToken = activeToken,
                fileId = remoteId,
                newName = newFile.fileName,
                oldParentId = oldSnap.remoteParentId,
                newParentId = resolvedParent,
              )
            }
            resolvedParent
          }

          db.deleteSnapshot(oldSnap.id)
          db.upsertSnapshot(
            FileSnapshotRecord(
              id = UUID.randomUUID().toString(),
              mappingId = oldSnap.mappingId,
              localUri = newFile.localUri,
              relativePath = newFile.relativePath,
              fileName = newFile.fileName,
              fileSize = newFile.fileSize,
              lastModified = newFile.lastModified,
              contentHash = oldSnap.contentHash,
              remoteFileId = remoteId,
              remoteParentId = targetParentId,
              seenAt = System.currentTimeMillis(),
            )
          )
          db.recordRenamedItem(
            mappingId = mapping.id,
            oldRelativePath = oldSnap.relativePath,
            newLocalUri = newFile.localUri,
            newFileName = newFile.fileName,
            newRelativePath = newFile.relativePath,
            mimeType = newFile.mimeType,
            fileSize = newFile.fileSize,
            lastModified = newFile.lastModified,
            contentHash = oldSnap.contentHash,
            sourceFolderName = mapping.localName,
            destinationFolderId = mapping.driveFolderId,
            destinationFolderName = mapping.driveFolderName,
            destinationPath = buildDestPath(mapping.driveFolderPath, newFile.relativePath),
            remoteFileId = remoteId,
          )
          db.markMappingSynced(mapping.id)
          uploadedInRun += 1
          lastUploadedName = newFile.fileName
          emitState()
        } catch (ex: AuthExpiredException) {
          db.updateRuntimeState("AUTH_EXPIRED", lastError = ex.message)
          notifications.showAlert(
            settings.notificationsEnabled,
            "Google Drive Reconnect Needed",
            ex.message ?: "Authorization expired during rename.",
          )
          SyncEventBus.emit(
            SyncEventBus.EVENT_AUTH_CHANGED,
            authManager.getConnectedAccount()?.toWritableMap(),
          )
          emitState()
          return false
        } catch (_: Exception) {
          // If remote rename fails (e.g., remote file missing), enqueue new file for upload.
          db.deleteSnapshot(oldSnap.id)
          db.enqueueOrUpdateUpload(
            mappingId = mapping.id,
            localUri = newFile.localUri,
            fileName = newFile.fileName,
            relativePath = newFile.relativePath,
            mimeType = newFile.mimeType,
            fileSize = newFile.fileSize,
            lastModified = newFile.lastModified,
            contentHash = oldSnap.contentHash,
            sourceFolderName = mapping.localName,
            destinationFolderId = mapping.driveFolderId,
            destinationFolderName = mapping.driveFolderName,
            destinationPath = buildDestPath(mapping.driveFolderPath, newFile.relativePath),
            remoteFileId = null,
            status = SyncFlowDbHelper.STATUS_PENDING,
          )
        }
      }

      val mappingsById = mappings.associateBy { it.id }

      for (deleted in pendingDeletes) {
        val mappingDeleteEnabled =
          mappingsById[deleted.mappingId]?.deleteRemoteOnLocalDelete == true
        val shouldDeleteRemote =
          settings.deleteRemoteOnLocalDelete || mappingDeleteEnabled
        if (shouldDeleteRemote && !deleted.remoteFileId.isNullOrBlank()) {
          try {
            driveClient.trashRemoteFile(token, deleted.remoteFileId)
          } catch (_: Exception) {
            // Keep snapshot if remote trash failed so next sync retries if needed.
            continue
          }
        }
        db.deleteSnapshot(deleted.id)
      }

      // 5. Promote any waiting items now that we're online and process queue.
      db.promoteWaitingForInternetToPending()
      val jobs = db.getPendingJobsForExecution(System.currentTimeMillis())
      var anyRetryScheduled = false
      var nextRetryDelaySec: Long? = null
      var anyHardFailure = false

      for ((jobIndex, job) in jobs.withIndex()) {
        val currentNet = connectivity.getNetworkStatus()
        if (!connectivity.canUploadOnCurrentNetwork(settings, currentNet)) {
          db.markAllWaitingForInternet()
          db.updateRuntimeState("PAUSED_OFFLINE", lastError = "Network connection lost during upload.")
          emitState()
          return true
        }

        val doc = DocumentFile.fromSingleUri(appContext, Uri.parse(job.localUri))
        if (doc == null || !doc.exists()) {
          db.markUploadFailed(
            itemId = job.id,
            errorMessage = "Source file was deleted or moved before upload.",
            errorCode = "SOURCE_MISSING",
            retryCount = job.retryCount,
            nextRetryAt = null,
            clearSessionUri = true,
          )
          anyHardFailure = true
          emitState()
          continue
        }

        val actualSize = doc.length()
        val actualMtime = doc.lastModified()
        if (actualSize != job.fileSize || actualMtime != job.lastModified) {
          val updatedHash = scanner.computeSha256(job.localUri)
          db.enqueueOrUpdateUpload(
            mappingId = job.mappingId,
            localUri = job.localUri,
            fileName = job.fileName,
            relativePath = job.relativePath,
            mimeType = job.mimeType,
            fileSize = actualSize,
            lastModified = actualMtime,
            contentHash = updatedHash,
            sourceFolderName = job.sourceFolderName,
            destinationFolderId = job.destinationFolderId,
            destinationFolderName = job.destinationFolderName,
            destinationPath = job.destinationPath,
            remoteFileId = job.remoteFileId,
            status = SyncFlowDbHelper.STATUS_FILE_MODIFIED,
          )
        }

        val freshJob = db.getUploadItemById(job.id) ?: continue
        db.updateRuntimeState("SYNCING", freshJob.fileName, freshJob.progress, permissionError)
        db.updateUploadProgress(freshJob.id, freshJob.bytesUploaded, freshJob.progress)
        emitState()

        try {
          val targetParentId = resolveTargetFolderId(
            token = token,
            rootDriveFolderId = freshJob.destinationFolderId,
            relativePath = freshJob.relativePath,
            cache = subfolderCache,
          )

          var lastNotifTime = 0L
          val remoteFileId = executeUploadWithAuthRetry(
            initialToken = token,
            onTokenRefreshed = { token = it },
          ) { activeToken ->
            driveClient.uploadFileResumable(
              accessToken = activeToken,
              localUriString = freshJob.localUri,
              fileName = freshJob.fileName,
              mimeType = freshJob.mimeType,
              totalSize = freshJob.fileSize,
              parentFolderId = targetParentId,
              existingRemoteFileId = freshJob.remoteFileId,
              existingSessionUri = freshJob.resumableSessionUri,
              onSessionCreated = { sessionUri ->
                db.updateUploadProgress(freshJob.id, freshJob.bytesUploaded, freshJob.progress, sessionUri)
              },
              onProgress = { bytesUploaded, percent ->
                val now = System.currentTimeMillis()
                db.updateUploadProgress(freshJob.id, bytesUploaded, percent)
                db.updateRuntimeState("SYNCING", freshJob.fileName, percent, permissionError)
                if (now - lastNotifTime >= 500L || percent >= 100.0) {
                  lastNotifTime = now
                  val pctInt = percent.toInt().coerceIn(0, 100)
                  onProgressUpdate?.invoke(freshJob.fileName, pctInt)
                  notifications.updateProgress(
                    settings.notificationsEnabled,
                    freshJob.fileName,
                    pctInt,
                    jobIndex + 1,
                    jobs.size,
                  )
                  emitState()
                }
              },
            )
          }

          db.markUploadSucceeded(freshJob.id, remoteFileId, freshJob.fileSize)
          uploadedInRun += 1
          lastUploadedName = freshJob.fileName
          scanner.recordUploadedSnapshot(
            mappingId = freshJob.mappingId,
            localUri = freshJob.localUri,
            relativePath = freshJob.relativePath,
            fileName = freshJob.fileName,
            fileSize = freshJob.fileSize,
            lastModified = freshJob.lastModified,
            contentHash = freshJob.contentHash,
            remoteFileId = remoteFileId,
            remoteParentId = targetParentId,
          )
          db.markMappingSynced(freshJob.mappingId)
          emitState()
        } catch (ex: AuthExpiredException) {
          db.updateRuntimeState("AUTH_EXPIRED", lastError = ex.message)
          notifications.clearProgress()
          notifications.showAlert(
            settings.notificationsEnabled,
            "Google Drive Reconnect Needed",
            ex.message ?: "Authorization expired during backup.",
          )
          SyncEventBus.emit(
            SyncEventBus.EVENT_AUTH_CHANGED,
            authManager.getConnectedAccount()?.toWritableMap(),
          )
          emitState()
          return false
        } catch (ex: DriveApiException) {
          if (ex.isAuthExpired) {
            authManager.markSessionExpired(ex.message)
            db.updateRuntimeState("AUTH_EXPIRED", lastError = ex.message)
            notifications.clearProgress()
            notifications.showAlert(
              settings.notificationsEnabled,
              "Google Drive Reconnect Needed",
              ex.message,
            )
            emitState()
            return false
          }

          val nextRetryCount = freshJob.retryCount + 1
          val canRetry = ex.isRetryable && nextRetryCount <= settings.maxRetries
          if (canRetry) {
            val delaySec = calculateBackoffSeconds(settings.retryBackoffBaseSeconds, freshJob.retryCount)
            val nextRetryAt = System.currentTimeMillis() + delaySec * 1000L
            db.markUploadFailed(
              itemId = freshJob.id,
              errorMessage = ex.message,
              errorCode = ex.errorCode,
              retryCount = nextRetryCount,
              nextRetryAt = nextRetryAt,
              clearSessionUri = ex.isSessionExpired,
            )
            anyRetryScheduled = true
            nextRetryDelaySec = minOf(nextRetryDelaySec ?: delaySec, delaySec)
          } else {
            db.markUploadFailed(
              itemId = freshJob.id,
              errorMessage = ex.message,
              errorCode = ex.errorCode,
              retryCount = nextRetryCount,
              nextRetryAt = null,
              clearSessionUri = ex.isSessionExpired,
            )
            anyHardFailure = true
          }
          emitState()
        } catch (ex: IOException) {
          val nextRetryCount = freshJob.retryCount + 1
          if (nextRetryCount <= settings.maxRetries) {
            val delaySec = calculateBackoffSeconds(settings.retryBackoffBaseSeconds, freshJob.retryCount)
            db.markUploadFailed(
              itemId = freshJob.id,
              errorMessage = "Network interruption during upload (${ex.message ?: "I/O error"}). Scheduled for retry.",
              errorCode = "NETWORK_IO",
              retryCount = nextRetryCount,
              nextRetryAt = System.currentTimeMillis() + delaySec * 1000L,
            )
            anyRetryScheduled = true
            nextRetryDelaySec = minOf(nextRetryDelaySec ?: delaySec, delaySec)
          } else {
            db.markUploadFailed(
              itemId = freshJob.id,
              errorMessage = "Upload failed after maximum retries: ${ex.message ?: "Network error"}",
              errorCode = "MAX_RETRIES_EXCEEDED",
              retryCount = nextRetryCount,
              nextRetryAt = null,
            )
            anyHardFailure = true
          }
          emitState()
        } catch (ex: Exception) {
          db.markUploadFailed(
            itemId = freshJob.id,
            errorMessage = ex.message ?: "Unexpected upload error.",
            errorCode = "UPLOAD_ERROR",
            retryCount = freshJob.retryCount + 1,
            nextRetryAt = null,
          )
          anyHardFailure = true
          emitState()
        }
      }

      notifications.clearProgress()

      if (anyRetryScheduled && nextRetryDelaySec != null) {
        SyncScheduler.scheduleDelayedRetry(appContext, nextRetryDelaySec)
      }

      if (anyHardFailure) {
        db.updateRuntimeState("ERROR", lastError = permissionError ?: "One or more uploads failed.")
        notifications.showAlert(
          settings.notificationsEnabled,
          "SyncFlow Upload Issue",
          "Some files could not be uploaded. Open SyncFlow to view details and retry.",
        )
      } else if (permissionError != null) {
        db.updateRuntimeState("ERROR", lastError = permissionError)
        notifications.showAlert(
          settings.notificationsEnabled,
          "Folder Access Needed",
          permissionError,
        )
      } else {
        db.updateRuntimeState("IDLE", markSuccessNow = true)
        if (uploadedInRun > 0) {
          val summaryMsg = if (uploadedInRun == 1 && lastUploadedName != null) {
            "Backed up \"$lastUploadedName\" to Google Drive."
          } else {
            "Backed up $uploadedInRun files to Google Drive."
          }
          notifications.showSummary(
            settings.notificationsEnabled,
            "SyncFlow Backup Complete",
            summaryMsg,
          )
        } else if (manualTrigger) {
          notifications.showSummary(
            settings.notificationsEnabled,
            "SyncFlow Up to Date",
            "No new or modified files found in your monitored folders.",
          )
        }
      }

      for (mapping in mappings) {
        if (scanner.hasPersistedReadPermission(mapping.localUri)) {
          db.markMappingSynced(mapping.id)
        }
      }

      emitState()
      return !anyHardFailure
    } finally {
      notifications.clearProgress()
      engineLock.unlock()
    }
  }

  private fun buildDestPath(driveRootPath: String, relativePath: String): String {
    val subDir = relativePath.substringBeforeLast('/', "")
    return if (subDir.isEmpty()) driveRootPath else "$driveRootPath / $subDir"
  }

  private fun resolveTargetFolderId(
    token: String,
    rootDriveFolderId: String,
    relativePath: String,
    cache: MutableMap<String, String>,
  ): String {
    val subDir = relativePath.substringBeforeLast('/', "")
    if (subDir.isEmpty()) return rootDriveFolderId
    val cacheKey = "$rootDriveFolderId/$subDir"
    cache[cacheKey]?.let { return it }
    val segments = subDir.split('/').filter { it.isNotBlank() }
    val resolved = driveClient.ensureSubfolderPath(token, rootDriveFolderId, segments)
    cache[cacheKey] = resolved
    return resolved
  }

  private fun <T> executeUploadWithAuthRetry(
    initialToken: String,
    onTokenRefreshed: (String) -> Unit,
    block: (String) -> T,
  ): T {
    return try {
      block(initialToken)
    } catch (ex: DriveApiException) {
      if (ex.isAuthExpired) {
        val refreshed = authManager.getValidAccessToken(forceRefresh = true)
        onTokenRefreshed(refreshed)
        block(refreshed)
      } else {
        throw ex
      }
    }
  }

  private fun calculateBackoffSeconds(baseSeconds: Int, retryCount: Int): Long {
    val base = baseSeconds.coerceAtLeast(10).toDouble()
    val exp = base * 2.0.pow(retryCount.coerceAtMost(8).toDouble())
    return min(3600L, exp.toLong())
  }

  private fun emitState() {
    val stats = db.getDashboardStats(authManager.getConnectedAccount())
    SyncEventBus.emit(SyncEventBus.EVENT_STATE_CHANGED, stats.toWritableMap())
  }

  companion object {
    private val engineLock = ReentrantLock()
  }
}
