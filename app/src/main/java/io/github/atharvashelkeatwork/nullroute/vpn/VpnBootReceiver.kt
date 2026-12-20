package io.github.atharvashelkeatwork.nullroute.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Opt-in auto-start: after a reboot the VPN is only brought back when the
 * user explicitly enabled it and did not pause protection.
 *
 * Always-on VPN is handled by the system itself; this receiver is for the
 * regular (manual) mode.
 */
class VpnBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val preferences = VpnPreferences(context)
        if (!preferences.autoStartOnBoot || preferences.pausedByUser) return

        val startIntent = Intent(context, NullRouteVpnService::class.java)
            .setAction(NullRouteVpnService.ACTION_START)
        try {
            ContextCompat.startForegroundService(context, startIntent)
        } catch (e: Exception) {
            // Background start restrictions: protection simply stays off
            // until the user opens the app.
            android.util.Log.w("VpnBootReceiver", "Could not start the VPN after boot", e)
        }
    }
}
