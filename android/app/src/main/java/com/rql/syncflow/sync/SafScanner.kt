package com.rql.syncflow.sync

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.rql.syncflow.data.FileSnapshotRecord
import com.rql.syncflow.data.FolderMappingRecord
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.data.SyncSettingsRecord
import java.security.MessageDigest
import java.util.UUID

data class ScannedSafFile(
  val localUri: String,
  val relativePath: String,
  val fileName: String,
  val mimeType: String,
  val fileSize: Long,
  val lastModified: Long,
)

data class FolderStats(
  val fileCount: Int,
  val totalBytes: Long,
)

data class ScanMappingResult(
  val queuedCount: Int,
  val renamedItems: List<Pair<FileSnapshotRecord, ScannedSafFile>>,
  val deletedSnapshots: List<FileSnapshotRecord>,
)

class SafScanner(private val context: Context) {
  private val appContext = context.applicationContext
  private val db = SyncFlowDbHelper.getInstance(appContext)

  fun hasPersistedReadPermission(treeUriString: String): Boolean {
    return try {
      val uri = Uri.parse(treeUriString)
      appContext.contentResolver.persistedUriPermissions.any { perm ->
        perm.uri == uri && perm.isReadPermission
      }
    } catch (_: Exception) {
      false
    }
  }

  fun formatReadablePath(treeUriString: String): String {
    return try {
      val uri = Uri.parse(treeUriString)
      val docId = DocumentsContract.getTreeDocumentId(uri)
      if (docId.startsWith("primary:")) {
        val rel = docId.removePrefix("primary:").trimStart('/')
        if (rel.isEmpty()) "Internal Storage" else "Internal Storage/$rel"
      } else {
        docId.replace(":", "/")
      }
    } catch (_: Exception) {
      treeUriString
    }
  }

  fun extractDisplayName(treeUriString: String): String {
    return try {
      val uri = Uri.parse(treeUriString)
      val doc = DocumentFile.fromTreeUri(appContext, uri)
      doc?.name?.takeIf { it.isNotBlank() }
        ?: formatReadablePath(treeUriString).substringAfterLast('/')
    } catch (_: Exception) {
      "Selected Folder"
    }
  }

  fun inspectFolderStats(treeUriString: String, settings: SyncSettingsRecord): FolderStats {
    val files = collectFiles(treeUriString, settings)
    val totalBytes = files.sumOf { it.fileSize }
    return FolderStats(fileCount = files.size, totalBytes = totalBytes)
  }

  fun collectFiles(treeUriString: String, settings: SyncSettingsRecord): List<ScannedSafFile> {
    val root = DocumentFile.fromTreeUri(appContext, Uri.parse(treeUriString))
    if (root == null || !root.exists() || !root.isDirectory) {
      return emptyList()
    }
    val maxBytes = settings.maxFileSizeMb.toLong() * 1024L * 1024L
    val excluded = settings.excludedExtensions.map { it.lowercase() }.toSet()
    val results = mutableListOf<ScannedSafFile>()

    fun walk(dir: DocumentFile, prefix: String) {
      val children = try {
        dir.listFiles()
      } catch (_: Exception) {
        emptyArray()
      }
      for (child in children) {
        val name = child.name ?: continue
        if (!settings.includeHiddenFiles && name.startsWith(".")) {
          continue
        }
        val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
        if (child.isDirectory) {
          walk(child, relPath)
        } else if (child.isFile) {
          val ext = name.substringAfterLast('.', "").lowercase()
          if (ext.isNotEmpty() && ext in excluded) continue
          val size = child.length()
          if (maxBytes > 0 && size > maxBytes) continue
          results.add(
            ScannedSafFile(
              localUri = child.uri.toString(),
              relativePath = relPath,
              fileName = name,
              mimeType = child.type ?: "application/octet-stream",
              fileSize = size,
              lastModified = child.lastModified(),
            )
          )
        }
      }
    }

    walk(root, "")
    return results
  }

  fun scanAndQueueMapping(
    mapping: FolderMappingRecord,
    settings: SyncSettingsRecord,
  ): ScanMappingResult {
    val currentFiles = collectFiles(mapping.localUri, settings)
    db.updateLocalFolderStats(
      mapping.localFolderId,
      currentFiles.size,
      currentFiles.sumOf { it.fileSize },
    )

    val existingSnapshots = db.getSnapshotsForMapping(mapping.id)
    val snapshotByPath = existingSnapshots.associateBy { it.relativePath }.toMutableMap()
    val currentByPath = currentFiles.associateBy { it.relativePath }

    var queued = 0
    val newOrChangedFiles = mutableListOf<ScannedSafFile>()

    // 1. Identify new and modified files by metadata + SHA-256 content hash.
    for (file in currentFiles) {
      val snap = snapshotByPath[file.relativePath]
      if (snap == null) {
        newOrChangedFiles.add(file)
      } else if (snap.fileSize != file.fileSize || snap.lastModified != file.lastModified) {
        val newHash = computeSha256(file.localUri) ?: ""
        if (newHash.isNotEmpty() && newHash == snap.contentHash) {
          // Timestamp touched without content change; refresh snapshot without re-upload.
          db.upsertSnapshot(
            snap.copy(
              lastModified = file.lastModified,
              seenAt = System.currentTimeMillis(),
            )
          )
        } else {
          db.enqueueOrUpdateUpload(
            mappingId = mapping.id,
            localUri = file.localUri,
            fileName = file.fileName,
            relativePath = file.relativePath,
            mimeType = file.mimeType,
            fileSize = file.fileSize,
            lastModified = file.lastModified,
            contentHash = newHash,
            sourceFolderName = mapping.localName,
            destinationFolderId = mapping.driveFolderId,
            destinationFolderName = mapping.driveFolderName,
            destinationPath = buildDisplayDestPath(mapping.driveFolderPath, file.relativePath),
            remoteFileId = snap.remoteFileId,
            status = SyncFlowDbHelper.STATUS_FILE_MODIFIED,
          )
          queued += 1
        }
      }
    }

    // 2. Detect deleted and renamed files among missing snapshot paths.
    val missingSnapshots = existingSnapshots.filter { !currentByPath.containsKey(it.relativePath) }
    val renamedPairs = mutableListOf<Pair<FileSnapshotRecord, ScannedSafFile>>()
    val matchedNewPaths = mutableSetOf<String>()

    // Compute hashes for new files so we can match renames accurately.
    val newFilesWithHashes = newOrChangedFiles.map { file ->
      file to (computeSha256(file.localUri) ?: "")
    }

    val effectiveDeleteRemote =
      settings.deleteRemoteOnLocalDelete || mapping.deleteRemoteOnLocalDelete
    for (missing in missingSnapshots) {
      val missingDir = missing.relativePath.substringBeforeLast('/', "")
      val match = newFilesWithHashes.firstOrNull { (candidate, hash) ->
        val candidateDir = candidate.relativePath.substringBeforeLast('/', "")
        val sameFolderOrDeleteEnabled =
          (missingDir == candidateDir) || effectiveDeleteRemote
        sameFolderOrDeleteEnabled &&
          candidate.relativePath !in matchedNewPaths &&
          missing.remoteFileId != null &&
          candidate.fileSize == missing.fileSize &&
          hash.isNotEmpty() &&
          hash == missing.contentHash
      }
      if (match != null) {
        matchedNewPaths.add(match.first.relativePath)
        renamedPairs.add(missing to match.first)
      }
    }

    // Queue truly new files that weren't matched as renames.
    for ((file, hash) in newFilesWithHashes) {
      if (file.relativePath in matchedNewPaths) continue
      db.enqueueOrUpdateUpload(
        mappingId = mapping.id,
        localUri = file.localUri,
        fileName = file.fileName,
        relativePath = file.relativePath,
        mimeType = file.mimeType,
        fileSize = file.fileSize,
        lastModified = file.lastModified,
        contentHash = hash,
        sourceFolderName = mapping.localName,
        destinationFolderId = mapping.driveFolderId,
        destinationFolderName = mapping.driveFolderName,
        destinationPath = buildDisplayDestPath(mapping.driveFolderPath, file.relativePath),
        remoteFileId = null,
        status = SyncFlowDbHelper.STATUS_PENDING,
      )
      queued += 1
    }

    val renamedOldIds = renamedPairs.map { it.first.id }.toSet()
    val deletedSnapshots = missingSnapshots.filter { it.id !in renamedOldIds }

    return ScanMappingResult(
      queuedCount = queued,
      renamedItems = renamedPairs,
      deletedSnapshots = deletedSnapshots,
    )
  }

  fun recordUploadedSnapshot(
    mappingId: String,
    localUri: String,
    relativePath: String,
    fileName: String,
    fileSize: Long,
    lastModified: Long,
    contentHash: String?,
    remoteFileId: String,
    remoteParentId: String,
  ) {
    val existing = db.getSnapshotsForMapping(mappingId)
      .firstOrNull { it.relativePath == relativePath }
    db.upsertSnapshot(
      FileSnapshotRecord(
        id = existing?.id ?: UUID.randomUUID().toString(),
        mappingId = mappingId,
        localUri = localUri,
        relativePath = relativePath,
        fileName = fileName,
        fileSize = fileSize,
        lastModified = lastModified,
        contentHash = contentHash ?: computeSha256(localUri).orEmpty(),
        remoteFileId = remoteFileId,
        remoteParentId = remoteParentId,
        seenAt = System.currentTimeMillis(),
      )
    )
  }

  fun computeSha256(uriString: String): String? {
    return try {
      val uri = Uri.parse(uriString)
      val digest = MessageDigest.getInstance("SHA-256")
      val buffer = ByteArray(64 * 1024)
      appContext.contentResolver.openInputStream(uri)?.use { stream ->
        while (true) {
          val n = stream.read(buffer)
          if (n <= 0) break
          digest.update(buffer, 0, n)
        }
      } ?: return null
      digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
      null
    }
  }

  private fun buildDisplayDestPath(driveRootPath: String, relativePath: String): String {
    val subDir = relativePath.substringBeforeLast('/', "")
    return if (subDir.isEmpty()) driveRootPath else "$driveRootPath / $subDir"
  }
}
