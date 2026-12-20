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
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.adshield.app.apps.InstalledAppsRepository
import com.adshield.app.filter.FilterListManager
import com.adshield.app.filter.FilterUpdateScheduler
import com.adshield.app.filter.UserRuleSet
import com.adshield.app.filter.UserRulesRepository
import com.adshield.app.log.QueryLogRepository
import com.adshield.app.ui.AdShieldApp
import com.adshield.app.ui.AdShieldTheme
import com.adshield.app.upstream.DohPreset
import com.adshield.app.vpn.AdShieldVpnService
import com.adshield.app.vpn.PrivateDnsDetector
import com.adshield.app.vpn.VpnPreferences
import com.adshield.app.vpn.VpnStatus
import com.adshield.app.vpn.VpnStatusRepository
import com.adshield.app.youtube.AccessibilityServiceState
import com.adshield.app.youtube.YouTubePreferences
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: VpnPreferences
    private lateinit var userRules: UserRulesRepository
    private lateinit var youtubePreferences: YouTubePreferences
    private lateinit var listManager: FilterListManager
    private lateinit var appsRepository: InstalledAppsRepository

    private var privateDnsActive by mutableStateOf(false)
    private var accessibilityEnabled by mutableStateOf(false)
    private var bypassedPackages by mutableStateOf<Set<String>>(emptySet())
    private var userRuleSet by mutableStateOf(UserRuleSet.EMPTY)
    private var dohPreset by mutableStateOf(DohPreset.CLOUDFLARE)
    private var autoStartOnBoot by mutableStateOf(false)
    private var autoSkipEnabled by mutableStateOf(true)
    private var autoMuteEnabled by mutableStateOf(true)
    private var chromeSecureDnsTipVisible by mutableStateOf(true)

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
        enableEdgeToEdge()

        preferences = VpnPreferences(this)
        userRules = UserRulesRepository(this)
        youtubePreferences = YouTubePreferences(this)
        listManager = FilterListManager(this)
        appsRepository = InstalledAppsRepository(this)

        bypassedPackages = preferences.bypassPackages
        userRuleSet = userRules.snapshot()
        dohPreset = preferences.dohPreset
        autoStartOnBoot = preferences.autoStartOnBoot
        autoSkipEnabled = youtubePreferences.autoSkipEnabled
        autoMuteEnabled = youtubePreferences.autoMuteEnabled
        chromeSecureDnsTipVisible = !preferences.chromeSecureDnsTipDismissed
        privateDnsActive = isPrivateDnsActive()
        accessibilityEnabled = isAccessibilityEnabled()

        setContent {
            AdShieldTheme {
                val status by VpnStatusRepository.holder.status.collectAsState()
                val logEntries by QueryLogRepository.store.entries.collectAsState()
                val syncState by listManager.syncState.collectAsState()

                AdShieldApp(
                    status = status,
                    privateDnsActive = privateDnsActive || status.privateDnsActive,
                    dohPreset = dohPreset,
                    autoStartOnBoot = autoStartOnBoot,
                    logEntries = logEntries,
                    bypassedPackages = bypassedPackages,
                    userRules = userRuleSet,
                    accessibilityEnabled = accessibilityEnabled,
                    autoSkipEnabled = autoSkipEnabled,
                    autoMuteEnabled = autoMuteEnabled,
                    syncState = syncState,
                    chromeSecureDnsTipVisible = chromeSecureDnsTipVisible,
                    appsRepository = appsRepository,
                    listManager = listManager,
                    onToggleProtection = { toggleProtection(status) },
                    onDohPresetSelected = ::selectDohPreset,
                    onAutoStartChanged = {
                        autoStartOnBoot = it
                        preferences.autoStartOnBoot = it
                    },
                    onAutoSkipChanged = {
                        autoSkipEnabled = it
                        youtubePreferences.autoSkipEnabled = it
                    },
                    onAutoMuteChanged = {
                        autoMuteEnabled = it
                        youtubePreferences.autoMuteEnabled = it
                    },
                    onOpenAccessibilitySettings = {
                        AccessibilityServiceState.openSettings(this)
                    },
                    onDismissChromeSecureDnsTip = {
                        preferences.chromeSecureDnsTipDismissed = true
                        chromeSecureDnsTipVisible = false
                    },
                    onAllowDomain = ::allowDomain,
                    onBlockDomain = ::blockDomain,
                    onClearLog = { QueryLogRepository.store.clear() },
                    onBypassChanged = ::setBypass,
                    onListsChanged = ::restartProtectionIfActive,
                )
            }
        }

        FilterUpdateScheduler.schedule(this)
        // First launch: the bundled list is only a fallback, so pull the
        // high-coverage remote lists once in the background.
        lifecycleScope.launch { listManager.ensureInitialSync() }
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        privateDnsActive = isPrivateDnsActive()
        accessibilityEnabled = isAccessibilityEnabled()
    }

    // --- protection --------------------------------------------------------

    private fun toggleProtection(status: VpnStatus) {
        when {
            status.running -> stopVpn()
            status.paused -> resumeVpn()
            else -> requestVpn()
        }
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

    private fun resumeVpn() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, AdShieldVpnService::class.java).setAction(AdShieldVpnService.ACTION_RESUME),
        )
    }

    private fun stopVpn() {
        startService(
            Intent(this, AdShieldVpnService::class.java).setAction(AdShieldVpnService.ACTION_STOP),
        )
    }

    /** Rebuilds the filter pipeline so rule/settings changes apply immediately. */
    private fun restartProtectionIfActive() {
        val status = VpnStatusRepository.holder.status.value
        if (!status.running && !status.paused) return
        ContextCompat.startForegroundService(
            this,
            Intent(this, AdShieldVpnService::class.java).setAction(AdShieldVpnService.ACTION_RESTART),
        )
    }

    // --- settings and rules -------------------------------------------------

    private fun selectDohPreset(preset: DohPreset) {
        if (preset == dohPreset) return
        dohPreset = preset
        preferences.dohPreset = preset
        restartProtectionIfActive()
    }

    private fun allowDomain(domain: String) {
        userRuleSet = userRules.allow(domain)
        restartProtectionIfActive()
    }

    private fun blockDomain(domain: String) {
        userRuleSet = userRules.block(domain)
        restartProtectionIfActive()
    }

    private fun setBypass(packageName: String, bypassed: Boolean) {
        val updated = if (bypassed) {
            bypassedPackages + packageName
        } else {
            bypassedPackages - packageName
        }
        if (updated == bypassedPackages) return
        preferences.bypassPackages = updated
        bypassedPackages = updated
        restartProtectionIfActive()
    }

    // --- environment --------------------------------------------------------

    private fun isPrivateDnsActive(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return false
        return PrivateDnsDetector.isActive(manager)
    }

    private fun isAccessibilityEnabled(): Boolean = AccessibilityServiceState.isEnabled(
        this,
        YouTubePreferences.ACCESSIBILITY_SERVICE_CLASS,
    )

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
