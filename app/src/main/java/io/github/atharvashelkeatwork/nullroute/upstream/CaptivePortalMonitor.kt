package io.github.atharvashelkeatwork.nullroute.upstream

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Android adapter that feeds captive-portal and validation events from
 * [ConnectivityManager] into the pure-Kotlin [ConnectivityWatchdog].
 *
 * While [NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL] is present the
 * watchdog pauses filtering; once the network is validated filtering resumes.
 */
class CaptivePortalMonitor(
    private val connectivityManager: ConnectivityManager,
    private val watchdog: ConnectivityWatchdog,
) {
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            when {
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ->
                    watchdog.onCaptivePortalDetected()

                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ->
                    watchdog.onNetworkValidated()
            }
        }

        override fun onLost(network: Network) {
            watchdog.onNetworkLost()
        }
    }

    fun start() {
        if (registered) return
        connectivityManager.registerDefaultNetworkCallback(callback)
        registered = true
    }

    fun stop() {
        if (!registered) return
        connectivityManager.unregisterNetworkCallback(callback)
        registered = false
    }
}
