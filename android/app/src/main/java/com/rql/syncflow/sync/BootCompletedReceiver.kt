package com.rql.syncflow.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rql.syncflow.data.SyncFlowDbHelper

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
      return
    }

    val db = SyncFlowDbHelper.getInstance(context)
    val settings = db.getSettings()
    if (!settings.autoSyncEnabled) return

    SyncScheduler.schedulePeriodicScan(context)
    val pending = db.getPendingJobsForExecution(System.currentTimeMillis())
    if (pending.isNotEmpty() || db.getFolderMappings().any { it.enabled }) {
      SyncScheduler.enqueueImmediateSync(context, userInitiated = false)
    }
  }
}
