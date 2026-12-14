package com.rql.syncflow

import android.app.Application
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost
import com.rql.syncflow.bridge.SyncFlowPackage
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.sync.ConnectivityMonitor
import com.rql.syncflow.sync.FolderMonitorManager
import com.rql.syncflow.sync.SyncScheduler

class MainApplication : Application(), ReactApplication {

  private lateinit var connectivityMonitor: ConnectivityMonitor
  private lateinit var folderMonitorManager: FolderMonitorManager

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          add(SyncFlowPackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    loadReactNative(this)

    connectivityMonitor = ConnectivityMonitor(this).apply { start() }
    folderMonitorManager = FolderMonitorManager(this).apply { refreshObservers() }

    val settings = SyncFlowDbHelper.getInstance(this).getSettings()
    if (settings.autoSyncEnabled) {
      SyncScheduler.schedulePeriodicScan(this)
    }
  }
}
