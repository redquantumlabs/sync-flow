package com.rql.syncflow.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

class SyncFlowDbHelper private constructor(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

  init {
    setWriteAheadLoggingEnabled(true)
  }

  override fun onConfigure(db: SQLiteDatabase) {
    super.onConfigure(db)
    db.setForeignKeyConstraintsEnabled(true)
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE local_folders (
        id TEXT PRIMARY KEY,
        tree_uri TEXT UNIQUE NOT NULL,
        display_name TEXT NOT NULL,
        readable_path TEXT NOT NULL,
        persisted_at INTEGER NOT NULL,
        last_scan_at INTEGER,
        file_count INTEGER NOT NULL DEFAULT 0,
        total_bytes INTEGER NOT NULL DEFAULT 0
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE folder_mappings (
        id TEXT PRIMARY KEY,
        local_folder_id TEXT NOT NULL UNIQUE,
        drive_folder_id TEXT NOT NULL,
        drive_folder_name TEXT NOT NULL,
        drive_folder_path TEXT NOT NULL,
        enabled INTEGER NOT NULL DEFAULT 1,
        delete_remote_on_local_delete INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL,
        last_synced_at INTEGER,
        FOREIGN KEY (local_folder_id) REFERENCES local_folders(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE file_snapshots (
        id TEXT PRIMARY KEY,
        mapping_id TEXT NOT NULL,
        local_uri TEXT NOT NULL,
        relative_path TEXT NOT NULL,
        file_name TEXT NOT NULL,
        file_size INTEGER NOT NULL,
        last_modified INTEGER NOT NULL,
        content_hash TEXT NOT NULL,
        remote_file_id TEXT,
        remote_parent_id TEXT,
        seen_at INTEGER NOT NULL,
        UNIQUE(mapping_id, relative_path),
        FOREIGN KEY (mapping_id) REFERENCES folder_mappings(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE upload_queue (
        id TEXT PRIMARY KEY,
        mapping_id TEXT NOT NULL,
        local_uri TEXT NOT NULL,
        file_name TEXT NOT NULL,
        relative_path TEXT NOT NULL,
        mime_type TEXT NOT NULL,
        file_size INTEGER NOT NULL,
        last_modified INTEGER NOT NULL,
        content_hash TEXT,
        source_folder_name TEXT NOT NULL,
        destination_folder_id TEXT NOT NULL,
        destination_folder_name TEXT NOT NULL,
        destination_path TEXT NOT NULL,
        remote_file_id TEXT,
        resumable_session_uri TEXT,
        status TEXT NOT NULL,
        progress REAL NOT NULL DEFAULT 0,
        bytes_uploaded INTEGER NOT NULL DEFAULT 0,
        error_message TEXT,
        error_code TEXT,
        retry_count INTEGER NOT NULL DEFAULT 0,
        next_retry_at INTEGER,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        uploaded_at INTEGER,
        FOREIGN KEY (mapping_id) REFERENCES folder_mappings(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )

    db.execSQL("CREATE INDEX idx_upload_queue_status ON upload_queue(status)")
    db.execSQL("CREATE INDEX idx_upload_queue_mapping ON upload_queue(mapping_id, relative_path)")

    db.execSQL(
      """
      CREATE TABLE app_settings (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        auto_sync_enabled INTEGER NOT NULL DEFAULT 1,
        wifi_only INTEGER NOT NULL DEFAULT 1,
        mobile_data_allowed INTEGER NOT NULL DEFAULT 0,
        battery_friendly INTEGER NOT NULL DEFAULT 1,
        max_retries INTEGER NOT NULL DEFAULT 5,
        retry_backoff_base_seconds INTEGER NOT NULL DEFAULT 30,
        background_sync_interval_minutes INTEGER NOT NULL DEFAULT 15,
        notifications_enabled INTEGER NOT NULL DEFAULT 1,
        excluded_extensions TEXT NOT NULL DEFAULT 'tmp,part,crdownload,lock',
        max_file_size_mb INTEGER NOT NULL DEFAULT 512,
        include_hidden_files INTEGER NOT NULL DEFAULT 0,
        delete_remote_on_local_delete INTEGER NOT NULL DEFAULT 0,
        onboarding_completed INTEGER NOT NULL DEFAULT 0,
        theme_mode TEXT NOT NULL DEFAULT 'system'
      )
      """.trimIndent()
    )

    db.execSQL("INSERT INTO app_settings (id) VALUES (1)")

    db.execSQL(
      """
      CREATE TABLE sync_runtime (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        last_sync_at INTEGER,
        sync_state TEXT NOT NULL DEFAULT 'IDLE',
        current_file_name TEXT,
        current_progress REAL NOT NULL DEFAULT 0,
        last_error TEXT
      )
      """.trimIndent()
    )

    db.execSQL("INSERT INTO sync_runtime (id) VALUES (1)")
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      db.execSQL(
        "ALTER TABLE folder_mappings ADD COLUMN delete_remote_on_local_delete INTEGER NOT NULL DEFAULT 0",
      )
    }
  }

  // ---------------- Local Folders ----------------

  @Synchronized
  fun upsertLocalFolder(
    treeUri: String,
    displayName: String,
    readablePath: String,
    fileCount: Int,
    totalBytes: Long,
  ): LocalFolderRecord {
    val db = writableDatabase
    val now = System.currentTimeMillis()
    val existingId = queryString(
      db,
      "SELECT id FROM local_folders WHERE tree_uri = ?",
      arrayOf(treeUri),
    )
    val id = existingId ?: UUID.randomUUID().toString()
    val values = ContentValues().apply {
      put("id", id)
      put("tree_uri", treeUri)
      put("display_name", displayName)
      put("readable_path", readablePath)
      put("persisted_at", now)
      put("file_count", fileCount)
      put("total_bytes", totalBytes)
    }
    if (existingId != null) {
      db.update("local_folders", values, "id = ?", arrayOf(id))
    } else {
      db.insertOrThrow("local_folders", null, values)
    }
    return getLocalFolderById(id)!!
  }

  @Synchronized
  fun updateLocalFolderStats(folderId: String, fileCount: Int, totalBytes: Long) {
    val values = ContentValues().apply {
      put("last_scan_at", System.currentTimeMillis())
      put("file_count", fileCount)
      put("total_bytes", totalBytes)
    }
    writableDatabase.update("local_folders", values, "id = ?", arrayOf(folderId))
  }

  @Synchronized
  fun getLocalFolderById(folderId: String): LocalFolderRecord? {
    readableDatabase.rawQuery(
      "SELECT * FROM local_folders WHERE id = ?",
      arrayOf(folderId),
    ).use { c ->
      return if (c.moveToFirst()) readLocalFolder(c) else null
    }
  }

  @Synchronized
  fun getLocalFolders(permissionChecker: (String) -> Boolean): List<LocalFolderRecord> {
    val list = mutableListOf<LocalFolderRecord>()
    readableDatabase.rawQuery(
      "SELECT * FROM local_folders ORDER BY persisted_at DESC",
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val base = readLocalFolder(c)
        list.add(base.copy(hasPermission = permissionChecker(base.treeUri)))
      }
    }
    return list
  }

  @Synchronized
  fun removeLocalFolder(folderId: String): String? {
    val db = writableDatabase
    val uri = queryString(db, "SELECT tree_uri FROM local_folders WHERE id = ?", arrayOf(folderId))
    db.delete("local_folders", "id = ?", arrayOf(folderId))
    return uri
  }

  private fun readLocalFolder(c: Cursor): LocalFolderRecord = LocalFolderRecord(
    id = c.getString(c.getColumnIndexOrThrow("id")),
    treeUri = c.getString(c.getColumnIndexOrThrow("tree_uri")),
    displayName = c.getString(c.getColumnIndexOrThrow("display_name")),
    readablePath = c.getString(c.getColumnIndexOrThrow("readable_path")),
    persistedAt = c.getLong(c.getColumnIndexOrThrow("persisted_at")),
    lastScanAt = c.getLongOrNull("last_scan_at"),
    fileCount = c.getInt(c.getColumnIndexOrThrow("file_count")),
    totalBytes = c.getLong(c.getColumnIndexOrThrow("total_bytes")),
    hasPermission = true,
  )

  // ---------------- Folder Mappings ----------------

  @Synchronized
  fun saveFolderMapping(
    localFolderId: String,
    driveFolderId: String,
    driveFolderName: String,
    driveFolderPath: String,
    enabled: Boolean,
  ): FolderMappingRecord {
    val db = writableDatabase
    val now = System.currentTimeMillis()
    val existingId = queryString(
      db,
      "SELECT id FROM folder_mappings WHERE local_folder_id = ?",
      arrayOf(localFolderId),
    )
    val previousDriveFolderId = if (existingId != null) {
      queryString(
        db,
        "SELECT drive_folder_id FROM folder_mappings WHERE id = ?",
        arrayOf(existingId),
      )
    } else {
      null
    }
    val id = existingId ?: UUID.randomUUID().toString()
    val values = ContentValues().apply {
      put("id", id)
      put("local_folder_id", localFolderId)
      put("drive_folder_id", driveFolderId)
      put("drive_folder_name", driveFolderName)
      put("drive_folder_path", driveFolderPath)
      put("enabled", if (enabled) 1 else 0)
      if (existingId == null) put("created_at", now)
    }
    if (existingId != null) {
      db.update("folder_mappings", values, "id = ?", arrayOf(id))
      if (previousDriveFolderId != null && previousDriveFolderId != driveFolderId) {
        // Destination path changed: reset snapshots so files upload to the new Drive folder.
        db.delete("file_snapshots", "mapping_id = ?", arrayOf(id))
      }
    } else {
      db.insertOrThrow("folder_mappings", null, values)
    }
    return getFolderMappingById(id)!!
  }

  @Synchronized
  fun toggleFolderMapping(mappingId: String, enabled: Boolean): FolderMappingRecord? {
    val values = ContentValues().apply {
      put("enabled", if (enabled) 1 else 0)
    }
    writableDatabase.update("folder_mappings", values, "id = ?", arrayOf(mappingId))
    return getFolderMappingById(mappingId)
  }

  @Synchronized
  fun setFolderMappingDeleteBehavior(mappingId: String, enabled: Boolean): FolderMappingRecord? {
    val values = ContentValues().apply {
      put("delete_remote_on_local_delete", if (enabled) 1 else 0)
    }
    writableDatabase.update("folder_mappings", values, "id = ?", arrayOf(mappingId))
    return getFolderMappingById(mappingId)
  }

  @Synchronized
  fun markMappingSynced(mappingId: String) {
    val values = ContentValues().apply {
      put("last_synced_at", System.currentTimeMillis())
    }
    writableDatabase.update("folder_mappings", values, "id = ?", arrayOf(mappingId))
  }

  @Synchronized
  fun removeFolderMapping(mappingId: String) {
    writableDatabase.delete("folder_mappings", "id = ?", arrayOf(mappingId))
  }

  @Synchronized
  fun getFolderMappingById(mappingId: String): FolderMappingRecord? {
    val sql =
      """
      SELECT m.*, lf.tree_uri, lf.display_name AS local_name, lf.readable_path AS local_path,
        (SELECT COUNT(*) FROM upload_queue uq WHERE uq.mapping_id = m.id AND uq.status = 'UPLOADED') AS uploaded_cnt,
        (SELECT COUNT(*) FROM upload_queue uq WHERE uq.mapping_id = m.id AND uq.status IN ('PENDING','UPLOADING','WAITING_FOR_INTERNET','FILE_MODIFIED')) AS pending_cnt
      FROM folder_mappings m
      JOIN local_folders lf ON lf.id = m.local_folder_id
      WHERE m.id = ?
      """.trimIndent()
    readableDatabase.rawQuery(sql, arrayOf(mappingId)).use { c ->
      return if (c.moveToFirst()) readFolderMapping(c) else null
    }
  }

  @Synchronized
  fun getFolderMappings(): List<FolderMappingRecord> {
    val sql =
      """
      SELECT m.*, lf.tree_uri, lf.display_name AS local_name, lf.readable_path AS local_path,
        (SELECT COUNT(*) FROM upload_queue uq WHERE uq.mapping_id = m.id AND uq.status = 'UPLOADED') AS uploaded_cnt,
        (SELECT COUNT(*) FROM upload_queue uq WHERE uq.mapping_id = m.id AND uq.status IN ('PENDING','UPLOADING','WAITING_FOR_INTERNET','FILE_MODIFIED')) AS pending_cnt
      FROM folder_mappings m
      JOIN local_folders lf ON lf.id = m.local_folder_id
      ORDER BY m.created_at DESC
      """.trimIndent()
    val list = mutableListOf<FolderMappingRecord>()
    readableDatabase.rawQuery(sql, null).use { c ->
      while (c.moveToNext()) {
        list.add(readFolderMapping(c))
      }
    }
    return list
  }

  private fun readFolderMapping(c: Cursor): FolderMappingRecord = FolderMappingRecord(
    id = c.getString(c.getColumnIndexOrThrow("id")),
    localFolderId = c.getString(c.getColumnIndexOrThrow("local_folder_id")),
    localUri = c.getString(c.getColumnIndexOrThrow("tree_uri")),
    localName = c.getString(c.getColumnIndexOrThrow("local_name")),
    localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
    driveFolderId = c.getString(c.getColumnIndexOrThrow("drive_folder_id")),
    driveFolderName = c.getString(c.getColumnIndexOrThrow("drive_folder_name")),
    driveFolderPath = c.getString(c.getColumnIndexOrThrow("drive_folder_path")),
    enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) == 1,
    deleteRemoteOnLocalDelete = c.getInt(c.getColumnIndexOrThrow("delete_remote_on_local_delete")) == 1,
    createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
    lastSyncedAt = c.getLongOrNull("last_synced_at"),
    uploadedCount = c.getInt(c.getColumnIndexOrThrow("uploaded_cnt")),
    pendingCount = c.getInt(c.getColumnIndexOrThrow("pending_cnt")),
  )

  // ---------------- File Snapshots ----------------

  @Synchronized
  fun getSnapshotsForMapping(mappingId: String): List<FileSnapshotRecord> {
    val list = mutableListOf<FileSnapshotRecord>()
    readableDatabase.rawQuery(
      "SELECT * FROM file_snapshots WHERE mapping_id = ?",
      arrayOf(mappingId),
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          FileSnapshotRecord(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            mappingId = c.getString(c.getColumnIndexOrThrow("mapping_id")),
            localUri = c.getString(c.getColumnIndexOrThrow("local_uri")),
            relativePath = c.getString(c.getColumnIndexOrThrow("relative_path")),
            fileName = c.getString(c.getColumnIndexOrThrow("file_name")),
            fileSize = c.getLong(c.getColumnIndexOrThrow("file_size")),
            lastModified = c.getLong(c.getColumnIndexOrThrow("last_modified")),
            contentHash = c.getString(c.getColumnIndexOrThrow("content_hash")),
            remoteFileId = c.getStringOrNull("remote_file_id"),
            remoteParentId = c.getStringOrNull("remote_parent_id"),
            seenAt = c.getLong(c.getColumnIndexOrThrow("seen_at")),
          )
        )
      }
    }
    return list
  }

  @Synchronized
  fun upsertSnapshot(snapshot: FileSnapshotRecord) {
    val values = ContentValues().apply {
      put("id", snapshot.id)
      put("mapping_id", snapshot.mappingId)
      put("local_uri", snapshot.localUri)
      put("relative_path", snapshot.relativePath)
      put("file_name", snapshot.fileName)
      put("file_size", snapshot.fileSize)
      put("last_modified", snapshot.lastModified)
      put("content_hash", snapshot.contentHash)
      if (snapshot.remoteFileId != null) put("remote_file_id", snapshot.remoteFileId) else putNull("remote_file_id")
      if (snapshot.remoteParentId != null) put("remote_parent_id", snapshot.remoteParentId) else putNull("remote_parent_id")
      put("seen_at", snapshot.seenAt)
    }
    writableDatabase.insertWithOnConflict(
      "file_snapshots",
      null,
      values,
      SQLiteDatabase.CONFLICT_REPLACE,
    )
  }

  @Synchronized
  fun deleteSnapshot(snapshotId: String) {
    writableDatabase.delete("file_snapshots", "id = ?", arrayOf(snapshotId))
  }

  // ---------------- Upload Queue ----------------

  @Synchronized
  fun enqueueOrUpdateUpload(
    mappingId: String,
    localUri: String,
    fileName: String,
    relativePath: String,
    mimeType: String,
    fileSize: Long,
    lastModified: Long,
    contentHash: String?,
    sourceFolderName: String,
    destinationFolderId: String,
    destinationFolderName: String,
    destinationPath: String,
    remoteFileId: String?,
    status: String,
  ): UploadItemRecord {
    val db = writableDatabase
    val now = System.currentTimeMillis()
    val existingId = queryString(
      db,
      """
      SELECT id FROM upload_queue
      WHERE mapping_id = ? AND relative_path = ?
        AND status IN ('PENDING','UPLOADING','WAITING_FOR_INTERNET','FILE_MODIFIED','FAILED')
      ORDER BY updated_at DESC LIMIT 1
      """.trimIndent(),
      arrayOf(mappingId, relativePath),
    )

    val id = existingId ?: UUID.randomUUID().toString()
    val values = ContentValues().apply {
      put("id", id)
      put("mapping_id", mappingId)
      put("local_uri", localUri)
      put("file_name", fileName)
      put("relative_path", relativePath)
      put("mime_type", mimeType)
      put("file_size", fileSize)
      put("last_modified", lastModified)
      if (contentHash != null) put("content_hash", contentHash) else putNull("content_hash")
      put("source_folder_name", sourceFolderName)
      put("destination_folder_id", destinationFolderId)
      put("destination_folder_name", destinationFolderName)
      put("destination_path", destinationPath)
      if (remoteFileId != null) put("remote_file_id", remoteFileId)
      put("status", status)
      put("progress", 0.0)
      put("bytes_uploaded", 0L)
      putNull("error_message")
      putNull("error_code")
      put("retry_count", 0)
      putNull("next_retry_at")
      put("updated_at", now)
      if (existingId == null) put("created_at", now)
    }

    if (existingId != null) {
      db.update("upload_queue", values, "id = ?", arrayOf(id))
    } else {
      db.insertOrThrow("upload_queue", null, values)
    }
    return getUploadItemById(id)!!
  }

  @Synchronized
  fun recordRenamedItem(
    mappingId: String,
    oldRelativePath: String,
    newLocalUri: String,
    newFileName: String,
    newRelativePath: String,
    mimeType: String,
    fileSize: Long,
    lastModified: Long,
    contentHash: String?,
    sourceFolderName: String,
    destinationFolderId: String,
    destinationFolderName: String,
    destinationPath: String,
    remoteFileId: String,
  ) {
    val db = writableDatabase
    val now = System.currentTimeMillis()
    val existingId = queryString(
      db,
      """
      SELECT id FROM upload_queue
      WHERE mapping_id = ? AND relative_path = ?
      ORDER BY updated_at DESC LIMIT 1
      """.trimIndent(),
      arrayOf(mappingId, oldRelativePath),
    )

    val id = existingId ?: UUID.randomUUID().toString()
    val values = ContentValues().apply {
      put("id", id)
      put("mapping_id", mappingId)
      put("local_uri", newLocalUri)
      put("file_name", newFileName)
      put("relative_path", newRelativePath)
      put("mime_type", mimeType)
      put("file_size", fileSize)
      put("last_modified", lastModified)
      if (contentHash != null) put("content_hash", contentHash)
      put("source_folder_name", sourceFolderName)
      put("destination_folder_id", destinationFolderId)
      put("destination_folder_name", destinationFolderName)
      put("destination_path", destinationPath)
      put("remote_file_id", remoteFileId)
      putNull("resumable_session_uri")
      put("status", STATUS_UPLOADED)
      put("progress", 100.0)
      put("bytes_uploaded", fileSize)
      putNull("error_message")
      putNull("error_code")
      putNull("next_retry_at")
      put("updated_at", now)
      put("uploaded_at", now)
      if (existingId == null) put("created_at", now)
    }

    if (existingId != null) {
      db.update("upload_queue", values, "id = ?", arrayOf(id))
    } else {
      db.insertOrThrow("upload_queue", null, values)
    }
  }

  @Synchronized
  fun getUploadItemById(id: String): UploadItemRecord? {
    readableDatabase.rawQuery(
      "SELECT * FROM upload_queue WHERE id = ?",
      arrayOf(id),
    ).use { c ->
      return if (c.moveToFirst()) readUploadItem(c) else null
    }
  }

  @Synchronized
  fun getUploadActivity(statusFilter: String?): List<UploadItemRecord> {
    val list = mutableListOf<UploadItemRecord>()
    val sql = if (statusFilter.isNullOrBlank()) {
      "SELECT * FROM upload_queue ORDER BY updated_at DESC LIMIT 300"
    } else {
      "SELECT * FROM upload_queue WHERE status = ? ORDER BY updated_at DESC LIMIT 300"
    }
    val args = if (statusFilter.isNullOrBlank()) null else arrayOf(statusFilter)
    readableDatabase.rawQuery(sql, args).use { c ->
      while (c.moveToNext()) {
        list.add(readUploadItem(c))
      }
    }
    return list
  }

  @Synchronized
  fun getPendingJobsForExecution(nowMs: Long): List<UploadItemRecord> {
    val list = mutableListOf<UploadItemRecord>()
    readableDatabase.rawQuery(
      """
      SELECT * FROM upload_queue
      WHERE status IN ('PENDING', 'FILE_MODIFIED', 'WAITING_FOR_INTERNET', 'UPLOADING')
         OR (status = 'FAILED' AND next_retry_at IS NOT NULL AND next_retry_at <= ?)
      ORDER BY created_at ASC
      """.trimIndent(),
      arrayOf(nowMs.toString()),
    ).use { c ->
      while (c.moveToNext()) {
        list.add(readUploadItem(c))
      }
    }
    return list
  }

  @Synchronized
  fun markAllWaitingForInternet() {
    val values = ContentValues().apply {
      put("status", STATUS_WAITING_FOR_INTERNET)
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update(
      "upload_queue",
      values,
      "status IN ('PENDING', 'FILE_MODIFIED', 'UPLOADING')",
      null,
    )
  }

  @Synchronized
  fun promoteWaitingForInternetToPending() {
    val values = ContentValues().apply {
      put("status", STATUS_PENDING)
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update(
      "upload_queue",
      values,
      "status = ?",
      arrayOf(STATUS_WAITING_FOR_INTERNET),
    )
  }

  @Synchronized
  fun updateUploadProgress(
    itemId: String,
    bytesUploaded: Long,
    progress: Double,
    resumableSessionUri: String? = null,
  ) {
    val values = ContentValues().apply {
      put("status", STATUS_UPLOADING)
      put("bytes_uploaded", bytesUploaded)
      put("progress", progress)
      if (resumableSessionUri != null) {
        put("resumable_session_uri", resumableSessionUri)
      }
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update("upload_queue", values, "id = ?", arrayOf(itemId))
  }

  @Synchronized
  fun markUploadSucceeded(
    itemId: String,
    remoteFileId: String,
    totalBytes: Long,
  ) {
    val now = System.currentTimeMillis()
    val values = ContentValues().apply {
      put("status", STATUS_UPLOADED)
      put("remote_file_id", remoteFileId)
      putNull("resumable_session_uri")
      put("progress", 100.0)
      put("bytes_uploaded", totalBytes)
      putNull("error_message")
      putNull("error_code")
      putNull("next_retry_at")
      put("updated_at", now)
      put("uploaded_at", now)
    }
    writableDatabase.update("upload_queue", values, "id = ?", arrayOf(itemId))
  }

  @Synchronized
  fun markUploadFailed(
    itemId: String,
    errorMessage: String,
    errorCode: String,
    retryCount: Int,
    nextRetryAt: Long?,
    clearSessionUri: Boolean = false,
  ) {
    val values = ContentValues().apply {
      put("status", STATUS_FAILED)
      put("error_message", errorMessage)
      put("error_code", errorCode)
      put("retry_count", retryCount)
      if (nextRetryAt != null) put("next_retry_at", nextRetryAt) else putNull("next_retry_at")
      if (clearSessionUri) putNull("resumable_session_uri")
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update("upload_queue", values, "id = ?", arrayOf(itemId))
  }

  @Synchronized
  fun retryUploadItem(itemId: String) {
    val values = ContentValues().apply {
      put("status", STATUS_PENDING)
      putNull("error_message")
      putNull("error_code")
      putNull("next_retry_at")
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update("upload_queue", values, "id = ?", arrayOf(itemId))
  }

  @Synchronized
  fun retryAllFailed() {
    val values = ContentValues().apply {
      put("status", STATUS_PENDING)
      putNull("error_message")
      putNull("error_code")
      put("retry_count", 0)
      putNull("next_retry_at")
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.update(
      "upload_queue",
      values,
      "status = ?",
      arrayOf(STATUS_FAILED),
    )
  }

  @Synchronized
  fun removeUploadItem(itemId: String) {
    writableDatabase.delete("upload_queue", "id = ?", arrayOf(itemId))
  }

  @Synchronized
  fun clearCompletedHistory() {
    writableDatabase.delete(
      "upload_queue",
      "status = ?",
      arrayOf(STATUS_UPLOADED),
    )
  }

  private fun readUploadItem(c: Cursor): UploadItemRecord = UploadItemRecord(
    id = c.getString(c.getColumnIndexOrThrow("id")),
    mappingId = c.getString(c.getColumnIndexOrThrow("mapping_id")),
    localUri = c.getString(c.getColumnIndexOrThrow("local_uri")),
    fileName = c.getString(c.getColumnIndexOrThrow("file_name")),
    relativePath = c.getString(c.getColumnIndexOrThrow("relative_path")),
    mimeType = c.getString(c.getColumnIndexOrThrow("mime_type")),
    fileSize = c.getLong(c.getColumnIndexOrThrow("file_size")),
    lastModified = c.getLong(c.getColumnIndexOrThrow("last_modified")),
    contentHash = c.getStringOrNull("content_hash"),
    sourceFolderName = c.getString(c.getColumnIndexOrThrow("source_folder_name")),
    destinationFolderId = c.getString(c.getColumnIndexOrThrow("destination_folder_id")),
    destinationFolderName = c.getString(c.getColumnIndexOrThrow("destination_folder_name")),
    destinationPath = c.getString(c.getColumnIndexOrThrow("destination_path")),
    remoteFileId = c.getStringOrNull("remote_file_id"),
    resumableSessionUri = c.getStringOrNull("resumable_session_uri"),
    status = c.getString(c.getColumnIndexOrThrow("status")),
    progress = c.getDouble(c.getColumnIndexOrThrow("progress")),
    bytesUploaded = c.getLong(c.getColumnIndexOrThrow("bytes_uploaded")),
    errorMessage = c.getStringOrNull("error_message"),
    errorCode = c.getStringOrNull("error_code"),
    retryCount = c.getInt(c.getColumnIndexOrThrow("retry_count")),
    nextRetryAt = c.getLongOrNull("next_retry_at"),
    createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
    updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
    uploadedAt = c.getLongOrNull("uploaded_at"),
  )

  // ---------------- Settings & Runtime State ----------------

  @Synchronized
  fun getSettings(): SyncSettingsRecord {
    readableDatabase.rawQuery("SELECT * FROM app_settings WHERE id = 1", null).use { c ->
      if (!c.moveToFirst()) return SyncSettingsRecord()
      val extCsv = c.getString(c.getColumnIndexOrThrow("excluded_extensions"))
      val exts = extCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
      return SyncSettingsRecord(
        autoSyncEnabled = c.getInt(c.getColumnIndexOrThrow("auto_sync_enabled")) == 1,
        wifiOnly = c.getInt(c.getColumnIndexOrThrow("wifi_only")) == 1,
        mobileDataAllowed = c.getInt(c.getColumnIndexOrThrow("mobile_data_allowed")) == 1,
        batteryFriendly = c.getInt(c.getColumnIndexOrThrow("battery_friendly")) == 1,
        maxRetries = c.getInt(c.getColumnIndexOrThrow("max_retries")),
        retryBackoffBaseSeconds = c.getInt(c.getColumnIndexOrThrow("retry_backoff_base_seconds")),
        backgroundSyncIntervalMinutes = c.getInt(c.getColumnIndexOrThrow("background_sync_interval_minutes")),
        notificationsEnabled = c.getInt(c.getColumnIndexOrThrow("notifications_enabled")) == 1,
        excludedExtensions = exts,
        maxFileSizeMb = c.getInt(c.getColumnIndexOrThrow("max_file_size_mb")),
        includeHiddenFiles = c.getInt(c.getColumnIndexOrThrow("include_hidden_files")) == 1,
        deleteRemoteOnLocalDelete = c.getInt(c.getColumnIndexOrThrow("delete_remote_on_local_delete")) == 1,
        onboardingCompleted = c.getInt(c.getColumnIndexOrThrow("onboarding_completed")) == 1,
        themeMode = c.getString(c.getColumnIndexOrThrow("theme_mode")),
      )
    }
  }

  @Synchronized
  fun updateSettings(updated: SyncSettingsRecord): SyncSettingsRecord {
    val values = ContentValues().apply {
      put("auto_sync_enabled", if (updated.autoSyncEnabled) 1 else 0)
      put("wifi_only", if (updated.wifiOnly) 1 else 0)
      put("mobile_data_allowed", if (updated.mobileDataAllowed) 1 else 0)
      put("battery_friendly", if (updated.batteryFriendly) 1 else 0)
      put("max_retries", updated.maxRetries)
      put("retry_backoff_base_seconds", updated.retryBackoffBaseSeconds)
      put("background_sync_interval_minutes", updated.backgroundSyncIntervalMinutes)
      put("notifications_enabled", if (updated.notificationsEnabled) 1 else 0)
      put("excluded_extensions", updated.excludedExtensions.joinToString(","))
      put("max_file_size_mb", updated.maxFileSizeMb)
      put("include_hidden_files", if (updated.includeHiddenFiles) 1 else 0)
      put("delete_remote_on_local_delete", if (updated.deleteRemoteOnLocalDelete) 1 else 0)
      put("onboarding_completed", if (updated.onboardingCompleted) 1 else 0)
      put("theme_mode", updated.themeMode)
    }
    writableDatabase.update("app_settings", values, "id = 1", null)
    return getSettings()
  }

  @Synchronized
  fun updateRuntimeState(
    syncState: String,
    currentFileName: String? = null,
    currentProgress: Double = 0.0,
    lastError: String? = null,
    markSuccessNow: Boolean = false,
  ) {
    val values = ContentValues().apply {
      put("sync_state", syncState)
      if (currentFileName != null) put("current_file_name", currentFileName) else putNull("current_file_name")
      put("current_progress", currentProgress)
      if (lastError != null) put("last_error", lastError) else putNull("last_error")
      if (markSuccessNow) put("last_sync_at", System.currentTimeMillis())
    }
    writableDatabase.update("sync_runtime", values, "id = 1", null)
  }

  @Synchronized
  fun getDashboardStats(account: DriveAccountRecord?): DashboardStatsRecord {
    val db = readableDatabase
    val monitoredCount = queryInt(
      db,
      "SELECT COUNT(*) FROM folder_mappings WHERE enabled = 1",
    )
    val uploadedCount = queryInt(
      db,
      "SELECT COUNT(*) FROM upload_queue WHERE status = 'UPLOADED'",
    )
    val pendingCount = queryInt(
      db,
      "SELECT COUNT(*) FROM upload_queue WHERE status IN ('PENDING', 'FILE_MODIFIED')",
    )
    val uploadingCount = queryInt(
      db,
      "SELECT COUNT(*) FROM upload_queue WHERE status = 'UPLOADING'",
    )
    val failedCount = queryInt(
      db,
      "SELECT COUNT(*) FROM upload_queue WHERE status = 'FAILED'",
    )
    val waitingInternetCount = queryInt(
      db,
      "SELECT COUNT(*) FROM upload_queue WHERE status = 'WAITING_FOR_INTERNET'",
    )

    var lastSyncAt: Long? = null
    var syncState = "IDLE"
    var currentFileName: String? = null
    var currentProgress = 0.0
    var lastError: String? = null

    db.rawQuery("SELECT * FROM sync_runtime WHERE id = 1", null).use { c ->
      if (c.moveToFirst()) {
        lastSyncAt = c.getLongOrNull("last_sync_at")
        syncState = c.getString(c.getColumnIndexOrThrow("sync_state"))
        currentFileName = c.getStringOrNull("current_file_name")
        currentProgress = c.getDouble(c.getColumnIndexOrThrow("current_progress"))
        lastError = c.getStringOrNull("last_error")
      }
    }

    if (account?.status == AuthStore.STATUS_EXPIRED) {
      syncState = "AUTH_EXPIRED"
      lastError = account.lastError
    }

    return DashboardStatsRecord(
      connectionStatus = account?.status ?: AuthStore.STATUS_DISCONNECTED,
      accountEmail = account?.email,
      monitoredFoldersCount = monitoredCount,
      totalUploadedCount = uploadedCount,
      pendingCount = pendingCount,
      uploadingCount = uploadingCount,
      failedCount = failedCount,
      waitingInternetCount = waitingInternetCount,
      lastSyncAt = lastSyncAt,
      syncState = syncState,
      currentFileName = currentFileName,
      currentProgress = currentProgress,
      lastError = lastError ?: account?.lastError,
    )
  }

  private fun queryString(db: SQLiteDatabase, sql: String, args: Array<String>): String? {
    db.rawQuery(sql, args).use { c ->
      return if (c.moveToFirst()) c.getString(0) else null
    }
  }

  private fun queryInt(db: SQLiteDatabase, sql: String): Int {
    db.rawQuery(sql, null).use { c ->
      return if (c.moveToFirst()) c.getInt(0) else 0
    }
  }

  private fun Cursor.getLongOrNull(column: String): Long? {
    val idx = getColumnIndexOrThrow(column)
    return if (isNull(idx)) null else getLong(idx)
  }

  private fun Cursor.getStringOrNull(column: String): String? {
    val idx = getColumnIndexOrThrow(column)
    return if (isNull(idx)) null else getString(idx)
  }

  companion object {
    private const val DB_NAME = "syncflow.db"
    private const val DB_VERSION = 2

    const val STATUS_PENDING = "PENDING"
    const val STATUS_UPLOADING = "UPLOADING"
    const val STATUS_UPLOADED = "UPLOADED"
    const val STATUS_FAILED = "FAILED"
    const val STATUS_WAITING_FOR_INTERNET = "WAITING_FOR_INTERNET"
    const val STATUS_FILE_MODIFIED = "FILE_MODIFIED"

    @Volatile
    private var instance: SyncFlowDbHelper? = null

    fun getInstance(context: Context): SyncFlowDbHelper {
      return instance ?: synchronized(this) {
        instance ?: SyncFlowDbHelper(context).also { instance = it }
      }
    }
  }
}
