package com.rql.syncflow.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rql.syncflow.data.SyncFlowDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FolderScanWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val db = SyncFlowDbHelper.getInstance(applicationContext)
    val settings = db.getSettings()
    if (!settings.autoSyncEnabled) {
      return@withContext Result.success()
    }

    val engine = SyncEngine(applicationContext)
    val queued = engine.scanFoldersOnly()
    val pending = db.getPendingJobsForExecution(System.currentTimeMillis())

    if (queued > 0 || pending.isNotEmpty()) {
      SyncScheduler.enqueueImmediateSync(applicationContext, userInitiated = false)
    }
    Result.success()
  }
}
