package com.adshield.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.adshield.app.vpn.AdShieldVpnService
import com.adshield.app.vpn.PrivateDnsDetector
import com.adshield.app.vpn.VpnPreferences
import com.adshield.app.vpn.VpnStatus
import com.adshield.app.vpn.VpnStatusRepository

class MainActivity : ComponentActivity() {

    private lateinit var preferences: VpnPreferences
    private var privateDnsActive by mutableStateOf(false)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) startVpn() else preferences.protectionRunning = false
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = VpnPreferences(this)
        privateDnsActive = isPrivateDnsActive()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val status by VpnStatusRepository.holder.status.collectAsState()
                    var autoStart by remember { mutableStateOf(preferences.autoStartOnBoot) }
                    Dashboard(
                        status = status,
                        autoStart = autoStart,
                        privateDnsActive = privateDnsActive || status.privateDnsActive,
                        onToggleProtection = { if (status.running) stopVpn() else requestVpn() },
                        onAutoStartChange = {
                            autoStart = it
                            preferences.autoStartOnBoot = it
                        },
                    )
                }
            }
        }
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        privateDnsActive = isPrivateDnsActive()
    }

    private fun requestVpn() {
        val consent = VpnService.prepare(this)
        if (consent != null) vpnPermissionLauncher.launch(consent) else startVpn()
    }

    private fun startVpn() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, AdShieldVpnService::class.java).setAction(AdShieldVpnService.ACTION_START),
        )
    }

    private fun stopVpn() {
        startService(
            Intent(this, AdShieldVpnService::class.java).setAction(AdShieldVpnService.ACTION_STOP),
        )
    }

    private fun isPrivateDnsActive(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return false
        return PrivateDnsDetector.isActive(manager)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun Dashboard(
    status: VpnStatus,
    autoStart: Boolean,
    privateDnsActive: Boolean,
    onToggleProtection: () -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = androidx.compose.ui.res.stringResource(R.string.dashboard_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = androidx.compose.ui.res.stringResource(
                if (status.running) R.string.dashboard_status_running else R.string.dashboard_status_stopped,
            ),
            style = MaterialTheme.typography.titleMedium,
        )

        if (privateDnsActive) {
            WarningCard(androidx.compose.ui.res.stringResource(R.string.dashboard_private_dns_warning))
        }
        if (status.captivePortalActive) {
            WarningCard(androidx.compose.ui.res.stringResource(R.string.dashboard_captive_portal))
        }
        if (status.paused) {
            Text(
                text = androidx.compose.ui.res.stringResource(
                    R.string.dashboard_paused,
                    status.pauseReason?.name ?: "?",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(onClick = onToggleProtection, modifier = Modifier.fillMaxWidth()) {
            Text(
                androidx.compose.ui.res.stringResource(
                    if (status.running) R.string.dashboard_stop else R.string.dashboard_start,
                ),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.dashboard_auto_start),
                modifier = Modifier.weight(1f),
            )
            Switch(checked = autoStart, onCheckedChange = onAutoStartChange)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(androidx.compose.ui.res.stringResource(R.string.dashboard_blocked, status.blockedQueries))
            Text(androidx.compose.ui.res.stringResource(R.string.dashboard_allowed, status.allowedQueries))
            Text(androidx.compose.ui.res.stringResource(R.string.dashboard_failed, status.failedQueries))
        }
    }
}

@Composable
private fun WarningCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
    }
}
