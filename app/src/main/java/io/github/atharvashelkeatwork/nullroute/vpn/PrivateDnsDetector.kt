package io.github.atharvashelkeatwork.nullroute.vpn

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Detects Android's Private DNS (DNS-over-TLS) setting.
 *
 * Private DNS sends port-853 traffic directly to the configured server, so it
 * bypasses our DNS-only TUN entirely. The UI must warn the user while it is
 * active. VPN networks are skipped: their [android.net.LinkProperties] do not
 * reflect the underlying network's Private DNS setting.
 */
object PrivateDnsDetector {

    @Suppress("DEPRECATION") // allNetworks has no synchronous replacement
    fun isActive(manager: ConnectivityManager, network: Network? = null): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (network != null && isPrivateDnsActive(manager, network)) return true
        return manager.allNetworks.any { candidate ->
            candidate != network && isPrivateDnsActive(manager, candidate)
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun isPrivateDnsActive(manager: ConnectivityManager, network: Network): Boolean {
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false
        return manager.getLinkProperties(network)?.isPrivateDnsActive == true
    }
}
