package io.github.atharvashelkeatwork.nullroute.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Auto-connect after reboot or app update.
 *
 * When "Start on boot" is enabled (the default once VPN consent exists),
 * the receiver starts [NullRouteVpnService] from the boot exemption
 * window. A stale user pause from the previous session is cleared so
 * the opt-in is honoured on every reboot.
 *
 * Always-on VPN is handled by the system itself; this receiver covers regular
 * (manual) mode. The UI points users to Android's Always-on VPN setting for
 * protection that resumes even before unlock and survives OEM restrictions.
 */
class VpnBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val preferences = VpnPreferences(context)
        when (
            BootStartPolicy.shouldAutoStart(
                action = intent.action,
                autoStartOnBoot = preferences.autoStartOnBoot,
                pausedByUser = preferences.pausedByUser,
            )
        ) {
            BootDecision.IGNORE -> return
            BootDecision.START_AND_CLEAR_PAUSE -> preferences.pausedByUser = false
            BootDecision.START -> Unit
        }

        // Without granted VPN consent establish() can never succeed; the
        // user must tap once in the app/tile to grant it. Never spin the
        // foreground service up just to fail.
        if (VpnService.prepare(context) != null) {
            Log.w(TAG, "Auto-start skipped: VPN consent not granted")
            return
        }

        val startIntent = Intent(context, NullRouteVpnService::class.java)
            .setAction(NullRouteVpnService.ACTION_START)
        try {
            ContextCompat.startForegroundService(context, startIntent)
        } catch (e: Exception) {
            // Some OEMs reject startForegroundService on boot; a normal start
            // is a best-effort fallback. Either way internet stays unblocked.
            Log.w(TAG, "Foreground start after boot failed; trying normal start", e)
            try {
                context.startService(startIntent)
            } catch (e2: Exception) {
                Log.w(TAG, "Could not start the VPN after boot", e2)
            }
        }
    }

    private companion object {
        const val TAG = "VpnBootReceiver"
    }
}
