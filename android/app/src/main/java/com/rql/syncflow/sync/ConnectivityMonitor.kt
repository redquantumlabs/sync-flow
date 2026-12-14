package com.rql.syncflow.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.rql.syncflow.data.NetworkStatusRecord
import com.rql.syncflow.data.SyncFlowDbHelper
import com.rql.syncflow.data.SyncSettingsRecord

class ConnectivityMonitor(context: Context) {
  private val appContext = context.applicationContext
  private val cm =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  @Volatile
  private var registered = false

  private val callback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      handleChange()
    }

    override fun onCapabilitiesChanged(
      network: Network,
      networkCapabilities: NetworkCapabilities,
    ) {
      handleChange()
    }

    override fun onLost(network: Network) {
      handleChange()
    }
  }

  fun start() {
    if (registered) return
    try {
      val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
      cm.registerNetworkCallback(request, callback)
      registered = true
    } catch (_: Exception) {
    }
  }

  fun stop() {
    if (!registered) return
    try {
      cm.unregisterNetworkCallback(callback)
    } catch (_: Exception) {
    } finally {
      registered = false
    }
  }

  private fun handleChange() {
    val status = getNetworkStatus()
    SyncEventBus.emit(SyncEventBus.EVENT_NETWORK_CHANGED, status.toWritableMap())

    val db = SyncFlowDbHelper.getInstance(appContext)
    val settings = db.getSettings()
    if (settings.autoSyncEnabled && canUploadOnCurrentNetwork(settings, status)) {
      db.promoteWaitingForInternetToPending()
      val pending = db.getPendingJobsForExecution(System.currentTimeMillis())
      if (pending.isNotEmpty()) {
        SyncScheduler.enqueueImmediateSync(appContext)
      }
    }
  }

  fun getNetworkStatus(): NetworkStatusRecord {
    val active = cm.activeNetwork ?: return NetworkStatusRecord(
      isConnected = false,
      isWifi = false,
      isMetered = false,
      typeLabel = "Offline",
    )
    val caps = cm.getNetworkCapabilities(active) ?: return NetworkStatusRecord(
      isConnected = false,
      isWifi = false,
      isMetered = false,
      typeLabel = "Offline",
    )

    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

    val label = when {
      !hasInternet -> "Offline"
      isWifi -> "Wi-Fi"
      isCellular -> "Mobile Data"
      else -> "Connected"
    }

    return NetworkStatusRecord(
      isConnected = hasInternet,
      isWifi = isWifi,
      isMetered = isMetered,
      typeLabel = label,
    )
  }

  fun canUploadOnCurrentNetwork(
    settings: SyncSettingsRecord,
    status: NetworkStatusRecord = getNetworkStatus(),
  ): Boolean {
    if (!status.isConnected) return false
    if (settings.wifiOnly && !status.isWifi) return false
    if (!settings.wifiOnly && !settings.mobileDataAllowed && !status.isWifi) return false
    return true
  }
}
