package com.rql.syncflow.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.rql.syncflow.MainActivity
import com.rql.syncflow.R

class SyncNotificationHelper(context: Context) {
  private val appContext = context.applicationContext
  private val manager =
    appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  init {
    ensureChannels()
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val progressChannel = NotificationChannel(
        CHANNEL_PROGRESS,
        "Backup Progress",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Shows ongoing Google Drive synchronization progress"
        setShowBadge(false)
      }

      val alertChannel = NotificationChannel(
        CHANNEL_ALERTS,
        "Backup Status & Alerts",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Backup completion summaries, sync errors, and account alerts"
      }

      manager.createNotificationChannel(progressChannel)
      manager.createNotificationChannel(alertChannel)
    }
  }

  private fun launchAppIntent(): PendingIntent {
    val intent = Intent(appContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
      appContext,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  fun buildProgressNotification(
    title: String,
    text: String,
    progressPercent: Int = 0,
    indeterminate: Boolean = false,
  ): Notification {
    return NotificationCompat.Builder(appContext, CHANNEL_PROGRESS)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
      .setContentTitle(title)
      .setContentText(text)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
      .setContentIntent(launchAppIntent())
      .build()
  }

  fun createForegroundInfo(
    title: String,
    text: String,
    progressPercent: Int = 0,
    indeterminate: Boolean = false,
  ): ForegroundInfo {
    val notification = buildProgressNotification(title, text, progressPercent, indeterminate)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(
        NOTIF_ID_PROGRESS,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      ForegroundInfo(NOTIF_ID_PROGRESS, notification)
    }
  }

  fun updateScanning(enabled: Boolean) {
    if (!enabled) return
    val notification = buildProgressNotification(
      title = "SyncFlow Backup",
      text = "Scanning monitored folders...",
      indeterminate = true,
    )
    safeNotify(NOTIF_ID_PROGRESS, notification)
  }

  fun updateProgress(
    enabled: Boolean,
    fileName: String,
    progressPercent: Int,
    currentIndex: Int = 0,
    totalCount: Int = 0,
  ) {
    if (!enabled) return
    val title = if (totalCount > 1 && currentIndex > 0) {
      "Syncing $currentIndex of $totalCount to Drive"
    } else {
      "Syncing to Google Drive"
    }
    val notification = buildProgressNotification(
      title = title,
      text = "$fileName ($progressPercent%)",
      progressPercent = progressPercent,
      indeterminate = false,
    )
    safeNotify(NOTIF_ID_PROGRESS, notification)
  }

  fun clearProgress() {
    manager.cancel(NOTIF_ID_PROGRESS)
  }

  fun showSummary(enabled: Boolean, title: String, message: String) {
    if (!enabled) return
    val notification = NotificationCompat.Builder(appContext, CHANNEL_ALERTS)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
      .setContentTitle(title)
      .setContentText(message)
      .setStyle(NotificationCompat.BigTextStyle().bigText(message))
      .setAutoCancel(true)
      .setContentIntent(launchAppIntent())
      .build()
    safeNotify(NOTIF_ID_SUMMARY, notification)
  }

  fun showAlert(enabled: Boolean, title: String, message: String) {
    if (!enabled) return
    val notification = NotificationCompat.Builder(appContext, CHANNEL_ALERTS)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
      .setContentTitle(title)
      .setContentText(message)
      .setStyle(NotificationCompat.BigTextStyle().bigText(message))
      .setAutoCancel(true)
      .setContentIntent(launchAppIntent())
      .build()
    safeNotify(NOTIF_ID_ALERT, notification)
  }

  private fun safeNotify(id: Int, notification: Notification) {
    try {
      manager.notify(id, notification)
    } catch (_: SecurityException) {
      // Missing POST_NOTIFICATIONS runtime permission on Android 13+; safe to ignore.
    }
  }

  companion object {
    const val CHANNEL_PROGRESS = "syncflow_progress"
    const val CHANNEL_ALERTS = "syncflow_alerts"
    const val NOTIF_ID_PROGRESS = 2001
    const val NOTIF_ID_ALERT = 2002
    const val NOTIF_ID_SUMMARY = 2003
  }
}
