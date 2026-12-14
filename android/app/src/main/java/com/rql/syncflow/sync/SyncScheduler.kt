package com.rql.syncflow.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.data.SyncSettingsRecord
import java.util.concurrent.TimeUnit

object SyncScheduler {
  private const val WORK_IMMEDIATE_SYNC = "syncflow_immediate_sync"
  private const val WORK_RETRY_SYNC = "syncflow_retry_sync"
  private const val WORK_PERIODIC_SCAN = "syncflow_periodic_scan"

  private fun buildNetworkConstraints(settings: SyncSettingsRecord): Constraints {
    val networkType = if (settings.wifiOnly || !settings.mobileDataAllowed) {
      NetworkType.UNMETERED
    } else {
      NetworkType.CONNECTED
    }
    return Constraints.Builder()
      .setRequiredNetworkType(networkType)
      .setRequiresBatteryNotLow(settings.batteryFriendly)
      .build()
  }

  fun enqueueImmediateSync(context: Context, userInitiated: Boolean = false) {
    val db = SyncFlowDbHelper.getInstance(context)
    val settings = db.getSettings()

    val builder = OneTimeWorkRequestBuilder<SyncWorker>()
      .setConstraints(buildNetworkConstraints(settings))
      .setBackoffCriteria(
        BackoffPolicy.EXPONENTIAL,
        settings.retryBackoffBaseSeconds.coerceAtLeast(10).toLong(),
        TimeUnit.SECONDS,
      )

    if (userInitiated) {
      builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
    }

    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
      WORK_IMMEDIATE_SYNC,
      if (userInitiated) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
      builder.build(),
    )
  }

  fun scheduleDelayedRetry(context: Context, delaySeconds: Long) {
    val db = SyncFlowDbHelper.getInstance(context)
    val settings = db.getSettings()
    val req = OneTimeWorkRequestBuilder<SyncWorker>()
      .setConstraints(buildNetworkConstraints(settings))
      .setInitialDelay(delaySeconds.coerceAtLeast(10L), TimeUnit.SECONDS)
      .setBackoffCriteria(
        BackoffPolicy.EXPONENTIAL,
        settings.retryBackoffBaseSeconds.coerceAtLeast(10).toLong(),
        TimeUnit.SECONDS,
      )
      .build()

    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
      WORK_RETRY_SYNC,
      ExistingWorkPolicy.REPLACE,
      req,
    )
  }

  fun schedulePeriodicScan(context: Context) {
    val db = SyncFlowDbHelper.getInstance(context)
    val settings = db.getSettings()
    val wm = WorkManager.getInstance(context.applicationContext)

    if (!settings.autoSyncEnabled) {
      wm.cancelUniqueWork(WORK_PERIODIC_SCAN)
      return
    }

    val interval = settings.backgroundSyncIntervalMinutes.coerceAtLeast(15).toLong()
    val constraints = Constraints.Builder()
      .setRequiresBatteryNotLow(settings.batteryFriendly)
      .build()

    val periodic = PeriodicWorkRequestBuilder<FolderScanWorker>(interval, TimeUnit.MINUTES)
      .setConstraints(constraints)
      .build()

    wm.enqueueUniquePeriodicWork(
      WORK_PERIODIC_SCAN,
      ExistingPeriodicWorkPolicy.UPDATE,
      periodic,
    )
  }

  fun cancelAll(context: Context) {
    val wm = WorkManager.getInstance(context.applicationContext)
    wm.cancelUniqueWork(WORK_IMMEDIATE_SYNC)
    wm.cancelUniqueWork(WORK_RETRY_SYNC)
    wm.cancelUniqueWork(WORK_PERIODIC_SCAN)
  }
}
