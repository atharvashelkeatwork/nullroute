package io.github.atharvashelkeatwork.nullroute

import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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

        setContent {
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            // The in-app override must also flip the system bar icon contrast.
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            NullRouteTheme(mode = themeMode) {
                val status by VpnStatusRepository.holder.status.collectAsState()
                val logEntries by QueryLogRepository.store.entries.collectAsState()
                val syncState by listManager.syncState.collectAsState()

                NullRouteApp(
                    status = status,
                    privateDnsActive = privateDnsActive || status.privateDnsActive,
                    dohPreset = dohPreset,
                    autoStartOnBoot = autoStartOnBoot,
                    themeMode = themeMode,
                    logEntries = logEntries,
                    bypassedPackages = bypassedPackages,
                    userRules = userRuleSet,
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
                    onCycleTheme = {
                        themeMode = themeMode.next()
                        themePreferences.mode = themeMode
                    },
                    onDismissChromeSecureDnsTip = {
                        preferences.chromeSecureDnsTipDismissed = true
                        chromeSecureDnsTipVisible = false
                    },
                    onAllowDomain = ::allowDomain,
                    onBlockDomain = ::blockDomain,
                    onClearDomain = ::clearDomain,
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
    }

    override fun onResume() {
        super.onResume()
        privateDnsActive = isPrivateDnsActive()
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
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_START),
        )
    }

    private fun resumeVpn() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_RESUME),
        )
    }

    private fun stopVpn() {
        startService(
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_STOP),
        )
    }

    /** Rebuilds the filter pipeline so rule/settings changes apply immediately. */
    private fun restartProtectionIfActive() {
        val status = VpnStatusRepository.holder.status.value
        if (!status.running && !status.paused) return
        ContextCompat.startForegroundService(
            this,
            Intent(this, NullRouteVpnService::class.java).setAction(NullRouteVpnService.ACTION_RESTART),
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
