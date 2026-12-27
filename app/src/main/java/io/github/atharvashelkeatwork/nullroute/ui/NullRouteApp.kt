package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.atharvashelkeatwork.nullroute.apps.InstalledAppsRepository
import io.github.atharvashelkeatwork.nullroute.filter.FilterListManager
import io.github.atharvashelkeatwork.nullroute.filter.FilterSyncState
import io.github.atharvashelkeatwork.nullroute.filter.UserRuleSet
import io.github.atharvashelkeatwork.nullroute.log.QueryLogEntry
import io.github.atharvashelkeatwork.nullroute.upstream.DohPreset
import io.github.atharvashelkeatwork.nullroute.vpn.VpnStatus
import kotlinx.coroutines.flow.StateFlow

/** Root Compose tree: flat terminal navigation bar plus the four tabs. */
@Composable
fun NullRouteApp(
    status: VpnStatus,
    privateDnsActive: Boolean,
    dohPreset: DohPreset,
    autoStartOnBoot: Boolean,
    themeMode: ThemeMode,
    // Passed as a flow, not a collected list: only the Logs tab collects it,
    // so live DNS traffic cannot recompose the other tabs.
    logEntries: StateFlow<List<QueryLogEntry>>,
    bypassedPackages: Set<String>,
    userRules: UserRuleSet,
    syncState: FilterSyncState,
    chromeSecureDnsTipVisible: Boolean,
    appsRepository: InstalledAppsRepository,
    listManager: FilterListManager,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    localSplitDnsEnabled: Boolean,
    localDomainSuffix: String,
    localTargetHost: String,
    onLocalSplitDnsChanged: (Boolean) -> Unit,
    onLocalSplitDnsSettingsChanged: (String, String) -> Unit,
    onTestLocalResolve: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onCycleTheme: () -> Unit,
    onDismissChromeSecureDnsTip: () -> Unit,
    onAllowDomain: (String) -> Unit,
    onBlockDomain: (String) -> Unit,
    onClearDomain: (String) -> Unit,
    onClearLog: () -> Unit,
    onBypassChanged: (String, Boolean) -> Unit,
    onListsChanged: () -> Unit,
) {
    val tabs = AppTab.entries
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val stateHolder = rememberSaveableStateHolder()
    val haptics = rememberHaptics()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            TerminalBottomBar(
                tabs = tabs,
                selectedIndex = tabIndex,
                onSelect = { index ->
                    if (index != tabIndex) {
                        haptics.tick()
                        tabIndex = index
                    }
                },
            )
        },
    ) { padding ->
        Crossfade(
            targetState = tabs[tabIndex],
            animationSpec = tween(durationMillis = 180),
            label = "tab-content",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) { tab ->
            stateHolder.SaveableStateProvider(tab.name) {
                when (tab) {
                    AppTab.STATUS -> DashboardScreen(
                        status = status,
                        privateDnsActive = privateDnsActive,
                        dohPreset = dohPreset,
                        autoStartOnBoot = autoStartOnBoot,
                        themeMode = themeMode,
                        activeRuleCount = maxOf(status.activeRuleCount, syncState.ruleCount),
                        syncing = syncState.syncing,
                        chromeSecureDnsTipVisible = chromeSecureDnsTipVisible,
                        onToggleProtection = onToggleProtection,
                        onDohPresetSelected = onDohPresetSelected,
                        onAutoStartChanged = onAutoStartChanged,
                        localSplitDnsEnabled = localSplitDnsEnabled,
                        localDomainSuffix = localDomainSuffix,
                        localTargetHost = localTargetHost,
                        lastResolvedLocalIp = status.localResolvedIp,
                        onLocalSplitDnsChanged = onLocalSplitDnsChanged,
                        onLocalSplitDnsSettingsChanged = onLocalSplitDnsSettingsChanged,
                        onTestLocalResolve = onTestLocalResolve,
                        onOpenVpnSettings = onOpenVpnSettings,
                        onCycleTheme = onCycleTheme,
                        onDismissChromeSecureDnsTip = onDismissChromeSecureDnsTip,
                    )

                    AppTab.LOGS -> LogsScreen(
                        entriesFlow = logEntries,
                        userRules = userRules,
                        onAllow = onAllowDomain,
                        onBlock = onBlockDomain,
                        onClearDomain = onClearDomain,
                        onClear = onClearLog,
                    )

                    AppTab.APPS -> AppsScreen(
                        repository = appsRepository,
                        bypassedPackages = bypassedPackages,
                        onBypassChanged = onBypassChanged,
                    )

                    AppTab.LISTS -> ListsScreen(
                        manager = listManager,
                        syncState = syncState,
                        onListsChanged = onListsChanged,
                    )
                }
            }
        }
    }
}

/**
 * Flat bottom bar: 1dp top hairline, 2dp active indicator rule and a 180ms
 * crossfade above. No elevation, no floating pill.
 */
@Composable
private fun TerminalBottomBar(
    tabs: List<AppTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            Row(modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedIndex
                    val tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                            )
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth(0.55f)
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}
