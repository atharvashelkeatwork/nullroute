package io.github.atharvashelkeatwork.nullroute

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.flow.collect
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import io.github.atharvashelkeatwork.nullroute.apps.DefaultBypassPackages
import io.github.atharvashelkeatwork.nullroute.apps.InstalledAppsRepository
import io.github.atharvashelkeatwork.nullroute.filter.FilterListManager
import io.github.atharvashelkeatwork.nullroute.filter.FilterUpdateScheduler
import io.github.atharvashelkeatwork.nullroute.filter.UserRuleSet
import io.github.atharvashelkeatwork.nullroute.filter.UserRulesRepository
import io.github.atharvashelkeatwork.nullroute.log.QueryLogRepository
import io.github.atharvashelkeatwork.nullroute.ui.NullRouteApp
import io.github.atharvashelkeatwork.nullroute.ui.NullRouteTheme
import io.github.atharvashelkeatwork.nullroute.ui.ThemeMode
import io.github.atharvashelkeatwork.nullroute.ui.ThemePreferences
import io.github.atharvashelkeatwork.nullroute.upstream.DohPreset
import io.github.atharvashelkeatwork.nullroute.vpn.NullRouteVpnService
import io.github.atharvashelkeatwork.nullroute.vpn.PrivateDnsDetector
import io.github.atharvashelkeatwork.nullroute.vpn.VpnPreferences
import io.github.atharvashelkeatwork.nullroute.vpn.VpnStatus
import io.github.atharvashelkeatwork.nullroute.vpn.VpnStatusRepository
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: VpnPreferences
    private lateinit var userRules: UserRulesRepository
    private lateinit var listManager: FilterListManager
    private lateinit var appsRepository: InstalledAppsRepository
    private lateinit var themePreferences: ThemePreferences

    private var privateDnsActive by mutableStateOf(false)
    private var batteryUnrestricted by mutableStateOf(true)
    private var bypassedPackages by mutableStateOf<Set<String>>(emptySet())
    private var userRuleSet by mutableStateOf(UserRuleSet.EMPTY)
    private var dohPreset by mutableStateOf(DohPreset.CLOUDFLARE)
    private var autoStartOnBoot by mutableStateOf(false)
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var chromeSecureDnsTipVisible by mutableStateOf(true)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) startVpn() else preferences.protectionRunning = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        preferences = VpnPreferences(this)
        userRules = UserRulesRepository(this)
        listManager = FilterListManager(this)
        appsRepository = InstalledAppsRepository(this)
        themePreferences = ThemePreferences(this)

        seedDefaultBypasses()
        bypassedPackages = preferences.bypassPackages
        userRuleSet = userRules.snapshot()
        dohPreset = preferences.dohPreset
        autoStartOnBoot = preferences.autoStartOnBoot
        themeMode = themePreferences.mode
        chromeSecureDnsTipVisible = !preferences.chromeSecureDnsTipDismissed
        privateDnsActive = isPrivateDnsActive()
        batteryUnrestricted = isBatteryUnrestricted()

        setContent {
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            // The in-app override must also flip the system bar icon contrast.
            // Keyed on darkTheme so window-controller writes happen only when
            // the theme actually changes, not on every recomposition.
            LaunchedEffect(darkTheme) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            NullRouteTheme(mode = themeMode) {
                val fullStatus by VpnStatusRepository.holder.status.collectAsState()
                // Counters change on every DNS query; the rest of the tree only
                // needs structural state. derivedStateOf stops NullRouteApp
                // from recomposing at DNS query rate.
                val status by remember {
                    derivedStateOf { fullStatus.withoutCounters() }
                }
                val syncState by listManager.syncState.collectAsState()

                // Stable callback instances: recreated lambdas would defeat
                // Compose skipping for the whole tree on every emission.
                val onToggleProtection = remember {
                    { toggleProtection(VpnStatusRepository.holder.status.value) }
                }
                val onAutoStartChanged = remember {
                    { enabled: Boolean ->
                        autoStartOnBoot = enabled
                        preferences.autoStartOnBoot = enabled
                    }
                }
                val onCycleTheme = remember {
                    {
                        themeMode = themeMode.next()
                        themePreferences.mode = themeMode
                    }
                }
                val onDismissChromeSecureDnsTip = remember {
                    {
                        preferences.chromeSecureDnsTipDismissed = true
                        chromeSecureDnsTipVisible = false
                    }
                }
                val onClearLog = remember { { QueryLogRepository.store.clear() } }

                NullRouteApp(
                    status = status,
                    privateDnsActive = privateDnsActive || status.privateDnsActive,
                    dohPreset = dohPreset,
                    autoStartOnBoot = autoStartOnBoot,
                    themeMode = themeMode,
                    logEntries = QueryLogRepository.store.entries,
                    bypassedPackages = bypassedPackages,
                    userRules = userRuleSet,
                    syncState = syncState,
                    chromeSecureDnsTipVisible = chromeSecureDnsTipVisible,
                    appsRepository = appsRepository,
                    listManager = listManager,
                    onToggleProtection = onToggleProtection,
                    onDohPresetSelected = remember { ::selectDohPreset },
                    onAutoStartChanged = onAutoStartChanged,
                    batteryUnrestricted = batteryUnrestricted,
                    onOpenBatterySettings = remember { ::openBatterySettings },
                    onOpenVpnSettings = remember { ::openVpnSettings },
                    onCycleTheme = onCycleTheme,
                    onDismissChromeSecureDnsTip = onDismissChromeSecureDnsTip,
                    onAllowDomain = remember { ::allowDomain },
                    onBlockDomain = remember { ::blockDomain },
                    onClearDomain = remember { ::clearDomain },
                    onClearLog = onClearLog,
                    onBypassChanged = remember { ::setBypass },
                    onListsChanged = remember { ::restartProtectionIfActive },
                )
            }
        }

        FilterUpdateScheduler.schedule(this)
        // First launch: the bundled list is only a fallback, so pull the
        // high-coverage remote lists once in the background.
        lifecycleScope.launch { listManager.ensureInitialSync() }
        // Remote list installs/updates take effect without tearing down the TUN.
        lifecycleScope.launch {
            var wasSyncing = false
            listManager.syncState.collect { sync ->
                if (wasSyncing && !sync.syncing && VpnStatusRepository.holder.status.value.running) {
                    reloadVpnRules()
                }
                wasSyncing = sync.syncing
            }
        }
    }

    override fun onResume() {
        super.onResume()
        privateDnsActive = isPrivateDnsActive()
        batteryUnrestricted = isBatteryUnrestricted()
    }

    /**
     * One-time migration: excludes installed UPI and banking apps from the VPN
     * so payments are never routed through the local DNS stack. The choices
     * remain user-toggleable in the Apps tab.
     */
    private fun seedDefaultBypasses() {
        if (preferences.bypassDefaultsSeeded) return

        val installed = installedPackages(DefaultBypassPackages.PACKAGES)
        val additions = DefaultBypassPackages.seedAdditions(preferences.bypassPackages, installed)
        if (additions.isNotEmpty()) {
            preferences.bypassPackages = preferences.bypassPackages + additions
            restartProtectionIfActive()
        }
        preferences.bypassDefaultsSeeded = true
    }

    private fun installedPackages(candidates: Collection<String>): Set<String> {
        val installed = packageManager.getInstalledApplications(0)
            .mapTo(HashSet()) { it.packageName }
        return candidates.filterTo(LinkedHashSet()) { it in installed }
    }

    // --- protection --------------------------------------------------------

    private fun toggleProtection(status: VpnStatus) {
        if (status.starting) return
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
        markAutoStartEnabled()
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_START),
        )
    }

    private fun resumeVpn() {
        markAutoStartEnabled()
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_RESUME),
        )
    }

    /** Turning protection on is the auto-connect opt-in; it must survive reboot. */
    private fun markAutoStartEnabled() {
        autoStartOnBoot = true
        preferences.autoStartOnBoot = true
    }

    private fun stopVpn() {
        startService(
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_STOP),
        )
    }

    /** Rebuilds the filter pipeline so bypass/DoH changes apply immediately. */
    private fun restartProtectionIfActive() {
        val status = VpnStatusRepository.holder.status.value
        if (!status.running && !status.paused) return
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_RESTART),
        )
    }

    /** Swaps in freshly downloaded filter rules without interrupting the tunnel. */
    private fun reloadVpnRules() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java)
                .setAction(NullRouteVpnService.ACTION_RELOAD_RULES),
        )
    }

    /** Opens Android's VPN settings where Always-on VPN can be enabled for nullroute. */
    private fun openVpnSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Intent(Settings.ACTION_VPN_SETTINGS)
        } else {
            Intent("android.net.vpn.SETTINGS")
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    /** Opens battery-optimization settings so nullroute can run unrestricted. */
    private fun openBatterySettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun isBatteryUnrestricted(): Boolean {
        val manager = getSystemService(PowerManager::class.java) ?: return true
        return manager.isIgnoringBatteryOptimizations(packageName)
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

    private fun clearDomain(domain: String) {
        userRuleSet = userRules.clear(domain)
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
}
