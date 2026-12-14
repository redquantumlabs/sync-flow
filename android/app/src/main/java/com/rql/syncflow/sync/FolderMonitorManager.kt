package com.rql.syncflow.sync

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import com.rql.syncflow.data.SyncFlowDbHelper

class FolderMonitorManager(context: Context) {
  private val appContext = context.applicationContext
  private val handler = Handler(Looper.getMainLooper())
  private val observers = mutableListOf<ContentObserver>()
  private var pendingSyncRunnable: Runnable? = null

  fun refreshObservers() {
    stop()
    val db = SyncFlowDbHelper.getInstance(appContext)
    val settings = db.getSettings()
    if (!settings.autoSyncEnabled) return

    val mappings = db.getFolderMappings().filter { it.enabled }
    for (mapping in mappings) {
      try {
        val treeUri = Uri.parse(mapping.localUri)
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childWatchUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val observer = object : ContentObserver(handler) {
          override fun onChange(selfChange: Boolean) {
            scheduleDebouncedSync()
          }
        }
        appContext.contentResolver.registerContentObserver(childWatchUri, true, observer)
        observers.add(observer)
      } catch (_: Exception) {
        // Some SAF providers do not support content observers; WorkManager periodic scan still covers them.
      }
    }
  }

  private fun scheduleDebouncedSync() {
    pendingSyncRunnable?.let { handler.removeCallbacks(it) }
    val runnable = Runnable {
      SyncScheduler.enqueueImmediateSync(appContext)
    }
    pendingSyncRunnable = runnable
    handler.postDelayed(runnable, 2500L)
  }

  fun stop() {
    pendingSyncRunnable?.let { handler.removeCallbacks(it) }
    pendingSyncRunnable = null
    for (obs in observers) {
      try {
        appContext.contentResolver.unregisterContentObserver(obs)
      } catch (_: Exception) {
      }
    }
    observers.clear()
  }
}
