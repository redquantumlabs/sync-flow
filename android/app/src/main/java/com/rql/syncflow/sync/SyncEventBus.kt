package com.rql.syncflow.sync

import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.WritableMap
import com.facebook.react.modules.core.DeviceEventManagerModule
import java.lang.ref.WeakReference

object SyncEventBus {
  const val EVENT_STATE_CHANGED = "SyncFlowStateChanged"
  const val EVENT_NETWORK_CHANGED = "SyncFlowNetworkChanged"
  const val EVENT_AUTH_CHANGED = "SyncFlowAuthChanged"

  @Volatile
  private var reactContextRef: WeakReference<ReactApplicationContext>? = null

  fun attach(context: ReactApplicationContext) {
    reactContextRef = WeakReference(context)
  }

  fun emit(eventName: String, payload: WritableMap? = null) {
    val ctx = reactContextRef?.get() ?: return
    if (!ctx.hasActiveReactInstance()) return
    try {
      ctx
        .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
        .emit(eventName, payload)
    } catch (_: Exception) {
      // Safe no-op if JS bridge is tearing down.
    }
  }
}
