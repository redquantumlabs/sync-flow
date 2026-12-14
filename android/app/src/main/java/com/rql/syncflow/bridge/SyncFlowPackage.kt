package com.rql.syncflow.bridge

import com.facebook.react.ReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.uimanager.ViewManager

class SyncFlowPackage : ReactPackage {
  override fun createNativeModules(reactContext: ReactApplicationContext): List<NativeModule> = listOf(
    SyncFlowAuthModule(reactContext),
    SyncFlowDriveModule(reactContext),
    SyncFlowFolderModule(reactContext),
    SyncFlowSyncModule(reactContext),
    SyncFlowSettingsModule(reactContext),
  )

  override fun createViewManagers(
    reactContext: ReactApplicationContext,
  ): List<ViewManager<*, *>> = emptyList()
}
