package com.rql.syncflow.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rql.syncflow.data.SyncFlowDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val settings = SyncFlowDbHelper.getInstance(applicationContext).getSettings()
    val notifications = SyncNotificationHelper(applicationContext)

    if (settings.notificationsEnabled) {
      try {
        setForeground(
          notifications.createForegroundInfo(
            title = "SyncFlow Backup",
            text = "Checking and uploading files to Google Drive...",
            indeterminate = true,
          )
        )
      } catch (_: Exception) {
        // Fallback cleanly if foreground promotion is disallowed in current state.
      }
    }

    val engine = SyncEngine(applicationContext)
    val ok = engine.runFullSync(manualTrigger = false) { fileName, pct ->
      if (settings.notificationsEnabled) {
        notifications.updateProgress(true, fileName, pct)
      }
    }

    if (ok) Result.success() else Result.success()
  }
}
