package io.github.atharvashelkeatwork.nullroute.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.annotation.SuppressLint
import androidx.core.content.ContextCompat
import io.github.atharvashelkeatwork.nullroute.MainActivity

/**
 * Quick Settings tile: starts/stops protection, or opens the app when the
 * VPN consent has not been granted yet.
 */
class NullRouteTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        setTileActive(VpnPreferences(this).protectionRunning)
    }

    override fun onClick() {
        super.onClick()

        if (VpnService.prepare(this) != null) {
            openConsent()
            return
        }

        val preferences = VpnPreferences(this)
        val intent = Intent(this, NullRouteVpnService::class.java)
        if (preferences.protectionRunning) {
            intent.action = NullRouteVpnService.ACTION_STOP
            startService(intent)
            setTileActive(false)
        } else {
            // Turning protection on via the tile is the auto-connect opt-in.
            preferences.autoStartOnBoot = true
            intent.action = NullRouteVpnService.ACTION_START
            ContextCompat.startForegroundService(this, intent)
            setTileActive(true)
        }
    }

    private fun setTileActive(active: Boolean) {
        qsTile?.apply {
            state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openConsent() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
