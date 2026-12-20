package com.adshield.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.adshield.app.apps.InstalledAppsRepository
import com.adshield.app.filter.FilterListManager
import com.adshield.app.filter.UserRuleSet
import com.adshield.app.log.QueryLogEntry
import com.adshield.app.upstream.DohPreset
import com.adshield.app.vpn.VpnStatus

/** Root Compose tree: bottom navigation plus the five tabs. */
@Composable
fun AdShieldApp(
    status: VpnStatus,
    privateDnsActive: Boolean,
    dohPreset: DohPreset,
    autoStartOnBoot: Boolean,
    logEntries: List<QueryLogEntry>,
    bypassedPackages: Set<String>,
    userRules: UserRuleSet,
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    appsRepository: InstalledAppsRepository,
    listManager: FilterListManager,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onAutoSkipChanged: (Boolean) -> Unit,
    onAutoMuteChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onAllowDomain: (String) -> Unit,
    onBlockDomain: (String) -> Unit,
    onClearLog: () -> Unit,
    onBypassChanged: (String, Boolean) -> Unit,
    onListsChanged: () -> Unit,
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = AppTab.entries

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = tabIndex == index,
                        onClick = { tabIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (tabs[tabIndex]) {
                AppTab.DASHBOARD -> DashboardScreen(
                    status = status,
                    privateDnsActive = privateDnsActive,
                    dohPreset = dohPreset,
                    autoStartOnBoot = autoStartOnBoot,
                    accessibilityEnabled = accessibilityEnabled,
                    autoSkipEnabled = autoSkipEnabled,
                    autoMuteEnabled = autoMuteEnabled,
                    onToggleProtection = onToggleProtection,
                    onDohPresetSelected = onDohPresetSelected,
                    onAutoStartChanged = onAutoStartChanged,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                )

                AppTab.YOUTUBE -> YouTubeScreen(
                    accessibilityEnabled = accessibilityEnabled,
                    autoSkipEnabled = autoSkipEnabled,
                    autoMuteEnabled = autoMuteEnabled,
                    onAutoSkipChanged = onAutoSkipChanged,
                    onAutoMuteChanged = onAutoMuteChanged,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                )

                AppTab.LOGS -> LogsScreen(
                    entries = logEntries,
                    userRules = userRules,
                    onAllow = onAllowDomain,
                    onBlock = onBlockDomain,
                    onClear = onClearLog,
                )

                AppTab.APPS -> AppsScreen(
                    repository = appsRepository,
                    bypassedPackages = bypassedPackages,
                    onBypassChanged = onBypassChanged,
                )

                AppTab.LISTS -> ListsScreen(
                    manager = listManager,
                    onListsChanged = onListsChanged,
                )
            }
        }
    }
}
