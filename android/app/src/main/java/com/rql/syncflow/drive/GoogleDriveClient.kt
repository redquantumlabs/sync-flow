package com.rql.syncflow.drive

import android.content.Context
import android.net.Uri
import com.rql.syncflow.data.DriveFolderRecord
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class DriveApiException(
  val code: Int,
  override val message: String,
  val errorCode: String,
  val isRetryable: Boolean = false,
  val isAuthExpired: Boolean = false,
  val isSessionExpired: Boolean = false,
) : Exception(message)

class GoogleDriveClient(context: Context) {
  private val appContext = context.applicationContext

  private val client = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .writeTimeout(60, TimeUnit.SECONDS)
    .build()

  fun getStorageQuota(accessToken: String): Pair<Long, Long> {
    val req = Request.Builder()
      .url("$DRIVE_API/about?fields=storageQuota")
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw parseDriveError(resp.code, raw)
      }
      val quota = JSONObject(raw).optJSONObject("storageQuota")
      val used = quota?.optString("usage", "0")?.toLongOrNull() ?: 0L
      val limit = quota?.optString("limit", "0")?.toLongOrNull() ?: 0L
      return used to limit
    }
  }

  fun listFolders(accessToken: String, parentId: String?): List<DriveFolderRecord> {
    val parent = parentId?.takeIf { it.isNotBlank() } ?: "root"
    val query = "'$parent' in parents and mimeType = '$FOLDER_MIME' and trashed = false"
    val encodedQ = URLEncoder.encode(query, "UTF-8")
    val url =
      "$DRIVE_API/files?q=$encodedQ&orderBy=name_natural&pageSize=200&fields=files(id,name,parents,modifiedTime)"

    val req = Request.Builder()
      .url(url)
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()

    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw parseDriveError(resp.code, raw)
      }
      val files = JSONObject(raw).optJSONArray("files") ?: JSONArray()
      val results = mutableListOf<DriveFolderRecord>()
      for (i in 0 until files.length()) {
        val obj = files.getJSONObject(i)
        val parents = obj.optJSONArray("parents")
        results.add(
          DriveFolderRecord(
            id = obj.getString("id"),
            name = obj.getString("name"),
            parentId = if (parents != null && parents.length() > 0) parents.getString(0) else parent,
            modifiedTime = obj.optString("modifiedTime", "").ifBlank { null },
          )
        )
      }
      return results
    }
  }

  fun createFolder(
    accessToken: String,
    name: String,
    parentId: String?,
  ): DriveFolderRecord {
    val parent = parentId?.takeIf { it.isNotBlank() } ?: "root"
    val payload = JSONObject().apply {
      put("name", name)
      put("mimeType", FOLDER_MIME)
      put("parents", JSONArray().put(parent))
    }
    val req = Request.Builder()
      .url("$DRIVE_API/files?fields=id,name,parents,modifiedTime")
      .header("Authorization", "Bearer $accessToken")
      .post(payload.toString().toRequestBody(JSON_MEDIA))
      .build()

    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw parseDriveError(resp.code, raw)
      }
      val obj = JSONObject(raw)
      return DriveFolderRecord(
        id = obj.getString("id"),
        name = obj.getString("name"),
        parentId = parent,
        modifiedTime = obj.optString("modifiedTime", "").ifBlank { null },
      )
    }
  }

  fun findFolderByName(
    accessToken: String,
    name: String,
    parentId: String,
  ): DriveFolderRecord? {
    val escaped = name.replace("'", "\\'")
    val query =
      "name = '$escaped' and '$parentId' in parents and mimeType = '$FOLDER_MIME' and trashed = false"
    val encodedQ = URLEncoder.encode(query, "UTF-8")
    val url = "$DRIVE_API/files?q=$encodedQ&pageSize=1&fields=files(id,name,parents,modifiedTime)"
    val req = Request.Builder()
      .url(url)
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) throw parseDriveError(resp.code, raw)
      val files = JSONObject(raw).optJSONArray("files") ?: return null
      if (files.length() == 0) return null
      val obj = files.getJSONObject(0)
      return DriveFolderRecord(
        id = obj.getString("id"),
        name = obj.getString("name"),
        parentId = parentId,
        modifiedTime = obj.optString("modifiedTime", "").ifBlank { null },
      )
    }
  }

  fun ensureSubfolderPath(
    accessToken: String,
    rootFolderId: String,
    relativeDirSegments: List<String>,
  ): String {
    var currentParent = rootFolderId
    for (segment in relativeDirSegments) {
      if (segment.isBlank()) continue
      val existing = findFolderByName(accessToken, segment, currentParent)
      currentParent = existing?.id ?: createFolder(accessToken, segment, currentParent).id
    }
    return currentParent
  }

  fun findFileInFolder(
    accessToken: String,
    fileName: String,
    parentId: String,
  ): String? {
    val escaped = fileName.replace("'", "\\'")
    val query =
      "name = '$escaped' and '$parentId' in parents and mimeType != '$FOLDER_MIME' and trashed = false"
    val encodedQ = URLEncoder.encode(query, "UTF-8")
    val req = Request.Builder()
      .url("$DRIVE_API/files?q=$encodedQ&pageSize=1&fields=files(id)")
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) throw parseDriveError(resp.code, raw)
      val files = JSONObject(raw).optJSONArray("files") ?: return null
      return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    }
  }

  fun moveAndRenameRemoteFile(
    accessToken: String,
    fileId: String,
    newName: String,
    oldParentId: String?,
    newParentId: String?,
  ) {
    val payload = JSONObject().put("name", newName)
    val queryParams = mutableListOf<String>()
    if (!newParentId.isNullOrBlank() && !oldParentId.isNullOrBlank() && newParentId != oldParentId) {
      queryParams.add("addParents=${URLEncoder.encode(newParentId, "UTF-8")}")
      queryParams.add("removeParents=${URLEncoder.encode(oldParentId, "UTF-8")}")
    }
    val suffix = if (queryParams.isEmpty()) "" else "?${queryParams.joinToString("&")}"
    val req = Request.Builder()
      .url("$DRIVE_API/files/$fileId$suffix")
      .header("Authorization", "Bearer $accessToken")
      .patch(payload.toString().toRequestBody(JSON_MEDIA))
      .build()
    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) throw parseDriveError(resp.code, raw)
    }
  }

  fun trashRemoteFile(accessToken: String, fileId: String) {
    val payload = JSONObject().put("trashed", true)
    val req = Request.Builder()
      .url("$DRIVE_API/files/$fileId")
      .header("Authorization", "Bearer $accessToken")
      .patch(payload.toString().toRequestBody(JSON_MEDIA))
      .build()
    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful && resp.code != 404) {
        throw parseDriveError(resp.code, raw)
      }
    }
  }

  fun uploadFileResumable(
    accessToken: String,
    localUriString: String,
    fileName: String,
    mimeType: String,
    totalSize: Long,
    parentFolderId: String,
    existingRemoteFileId: String?,
    existingSessionUri: String?,
    onSessionCreated: (String) -> Unit,
    onProgress: (bytesUploaded: Long, percent: Double) -> Unit,
  ): String {
    val uri = Uri.parse(localUriString)
    val resolvedMime = mimeType.ifBlank { "application/octet-stream" }

    // Zero-byte files cannot use Content-Range chunking cleanly; use simple media/multipart upload.
    if (totalSize == 0L) {
      return uploadEmptyFile(
        accessToken = accessToken,
        fileName = fileName,
        mimeType = resolvedMime,
        parentFolderId = parentFolderId,
        existingRemoteFileId = existingRemoteFileId,
      )
    }

    var sessionUri = existingSessionUri
    var startOffset = 0L

    if (!sessionUri.isNullOrBlank()) {
      val probeResult = probeSessionOffset(sessionUri, totalSize)
      when (probeResult) {
        is SessionProbe.Completed -> {
          onProgress(totalSize, 100.0)
          return probeResult.fileId
        }
        is SessionProbe.ResumeAt -> {
          startOffset = probeResult.nextByte
          onProgress(startOffset, (startOffset * 100.0) / totalSize)
        }
        SessionProbe.Expired -> {
          sessionUri = null
          startOffset = 0L
        }
      }
    }

    if (sessionUri.isNullOrBlank()) {
      val targetRemoteId = existingRemoteFileId ?: findFileInFolder(accessToken, fileName, parentFolderId)
      sessionUri = initiateResumableSession(
        accessToken = accessToken,
        fileName = fileName,
        mimeType = resolvedMime,
        totalSize = totalSize,
        parentFolderId = parentFolderId,
        remoteFileId = targetRemoteId,
      )
      onSessionCreated(sessionUri)
    }

    val input = appContext.contentResolver.openInputStream(uri)
      ?: throw DriveApiException(
        code = 0,
        message = "Source file is no longer accessible or was deleted.",
        errorCode = "SOURCE_UNREADABLE",
        isRetryable = false,
      )

    input.use { stream ->
      skipFully(stream, startOffset)
      val buffer = ByteArray(CHUNK_SIZE_BYTES)
      var offset = startOffset

      while (offset < totalSize) {
        val maxRead = minOf(CHUNK_SIZE_BYTES.toLong(), totalSize - offset).toInt()
        var readTotal = 0
        while (readTotal < maxRead) {
          val n = stream.read(buffer, readTotal, maxRead - readTotal)
          if (n == -1) break
          readTotal += n
        }
        if (readTotal <= 0) {
          throw DriveApiException(
            code = 0,
            message = "File size changed or ended unexpectedly during upload.",
            errorCode = "FILE_MODIFIED_DURING_UPLOAD",
            isRetryable = true,
          )
        }

        val chunkEnd = offset + readTotal - 1
        val body = object : RequestBody() {
          override fun contentType() = resolvedMime.toMediaType()
          override fun contentLength() = readTotal.toLong()
          override fun writeTo(sink: BufferedSink) {
            sink.write(buffer, 0, readTotal)
          }
        }

        val chunkReq = Request.Builder()
          .url(sessionUri)
          .header("Content-Range", "bytes $offset-$chunkEnd/$totalSize")
          .put(body)
          .build()

        client.newCall(chunkReq).execute().use { resp ->
          val respBody = resp.body?.string().orEmpty()
          if (resp.code == 308) {
            offset += readTotal
            onProgress(offset, (offset * 100.0) / totalSize)
          } else if (resp.isSuccessful) {
            val fileId = JSONObject(respBody).getString("id")
            onProgress(totalSize, 100.0)
            return fileId
          } else {
            throw parseDriveError(resp.code, respBody)
          }
        }
      }
    }

    throw DriveApiException(
      code = 0,
      message = "Upload finished streaming without confirmation from Google Drive.",
      errorCode = "INCOMPLETE_UPLOAD",
      isRetryable = true,
    )
  }

  private fun uploadEmptyFile(
    accessToken: String,
    fileName: String,
    mimeType: String,
    parentFolderId: String,
    existingRemoteFileId: String?,
  ): String {
    val targetId = existingRemoteFileId ?: findFileInFolder(accessToken, fileName, parentFolderId)
    val metadata = JSONObject().apply {
      put("name", fileName)
      if (targetId == null) {
        put("parents", JSONArray().put(parentFolderId))
      }
    }
    val url = if (targetId != null) {
      "$UPLOAD_API/files/$targetId?uploadType=resumable"
    } else {
      "$UPLOAD_API/files?uploadType=resumable"
    }
    val initReq = Request.Builder()
      .url(url)
      .header("Authorization", "Bearer $accessToken")
      .header("X-Upload-Content-Type", mimeType)
      .header("X-Upload-Content-Length", "0")
      .let { b ->
        if (targetId != null) b.patch(metadata.toString().toRequestBody(JSON_MEDIA))
        else b.post(metadata.toString().toRequestBody(JSON_MEDIA))
      }
      .build()

    val sessionUri = client.newCall(initReq).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) throw parseDriveError(resp.code, raw)
      resp.header("Location") ?: throw DriveApiException(0, "Missing Drive upload session URI.", "NO_SESSION", isRetryable = true)
    }

    val putReq = Request.Builder()
      .url(sessionUri)
      .header("Content-Range", "bytes */0")
      .put(ByteArray(0).toRequestBody(mimeType.toMediaType()))
      .build()
    return client.newCall(putReq).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) throw parseDriveError(resp.code, raw)
      JSONObject(raw).getString("id")
    }
  }

  private fun initiateResumableSession(
    accessToken: String,
    fileName: String,
    mimeType: String,
    totalSize: Long,
    parentFolderId: String,
    remoteFileId: String?,
  ): String {
    val metadata = JSONObject().apply {
      put("name", fileName)
      if (remoteFileId == null) {
        put("parents", JSONArray().put(parentFolderId))
      }
    }
    val url = if (remoteFileId != null) {
      "$UPLOAD_API/files/$remoteFileId?uploadType=resumable"
    } else {
      "$UPLOAD_API/files?uploadType=resumable"
    }
    val builder = Request.Builder()
      .url(url)
      .header("Authorization", "Bearer $accessToken")
      .header("X-Upload-Content-Type", mimeType)
      .header("X-Upload-Content-Length", totalSize.toString())

    val req = if (remoteFileId != null) {
      builder.patch(metadata.toString().toRequestBody(JSON_MEDIA)).build()
    } else {
      builder.post(metadata.toString().toRequestBody(JSON_MEDIA)).build()
    }

    client.newCall(req).execute().use { resp ->
      val raw = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw parseDriveError(resp.code, raw)
      }
      return resp.header("Location")
        ?: throw DriveApiException(
          code = resp.code,
          message = "Google Drive did not return a resumable upload URI.",
          errorCode = "MISSING_UPLOAD_URI",
          isRetryable = true,
        )
    }
  }

  private sealed class SessionProbe {
    data class Completed(val fileId: String) : SessionProbe()
    data class ResumeAt(val nextByte: Long) : SessionProbe()
    data object Expired : SessionProbe()
  }

  private fun probeSessionOffset(sessionUri: String, totalSize: Long): SessionProbe {
    return try {
      val req = Request.Builder()
        .url(sessionUri)
        .header("Content-Range", "bytes */$totalSize")
        .put(ByteArray(0).toRequestBody(null))
        .build()
      client.newCall(req).execute().use { resp ->
        when {
          resp.isSuccessful -> {
            val raw = resp.body?.string().orEmpty()
            val fileId = JSONObject(raw).getString("id")
            SessionProbe.Completed(fileId)
          }
          resp.code == 308 -> {
            val range = resp.header("Range")
            val lastByte = range?.substringAfter("-", "")?.toLongOrNull()
            SessionProbe.ResumeAt(if (lastByte != null) lastByte + 1 else 0L)
          }
          resp.code == 404 || resp.code == 410 -> SessionProbe.Expired
          else -> SessionProbe.Expired
        }
      }
    } catch (_: IOException) {
      SessionProbe.ResumeAt(0L)
    }
  }

  private fun skipFully(stream: java.io.InputStream, bytesToSkip: Long) {
    var remaining = bytesToSkip
    while (remaining > 0) {
      val skipped = stream.skip(remaining)
      if (skipped > 0) {
        remaining -= skipped
      } else {
        if (stream.read() == -1) break
        remaining -= 1
      }
    }
  }

  private fun parseDriveError(httpCode: Int, body: String): DriveApiException {
    var apiMessage = "Google Drive error (HTTP $httpCode)"
    var reason = "DRIVE_HTTP_$httpCode"
    try {
      val errObj = JSONObject(body).optJSONObject("error")
      if (errObj != null) {
        apiMessage = errObj.optString("message", apiMessage)
        val errors = errObj.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
          reason = errors.getJSONObject(0).optString("reason", reason)
        }
      }
    } catch (_: Exception) {
    }

    return when (httpCode) {
      401 -> DriveApiException(
        code = httpCode,
        message = "Google Drive session expired. Please reconnect your account.",
        errorCode = "AUTH_EXPIRED",
        isRetryable = false,
        isAuthExpired = true,
      )
      403 -> {
        val isQuota = reason.contains("Quota", ignoreCase = true) ||
          apiMessage.contains("storage quota", ignoreCase = true)
        val isRate = reason.contains("RateLimit", ignoreCase = true)
        DriveApiException(
          code = httpCode,
          message = if (isQuota) "Google Drive storage quota exceeded." else apiMessage,
          errorCode = if (isQuota) "QUOTA_EXCEEDED" else reason,
          isRetryable = isRate,
        )
      }
      404, 410 -> DriveApiException(
        code = httpCode,
        message = apiMessage,
        errorCode = reason,
        isRetryable = true,
        isSessionExpired = true,
      )
      429, 500, 502, 503, 504 -> DriveApiException(
        code = httpCode,
        message = "Temporary Google Drive service issue ($httpCode). Will retry automatically.",
        errorCode = reason,
        isRetryable = true,
      )
      else -> DriveApiException(
        code = httpCode,
        message = apiMessage,
        errorCode = reason,
        isRetryable = false,
      )
    }
  }

  companion object {
    private const val DRIVE_API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD_API = "https://www.googleapis.com/upload/drive/v3"
    private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    // Must be a multiple of 256 KiB per Google Drive resumable upload spec.
    private const val CHUNK_SIZE_BYTES = 512 * 1024
  }
}
