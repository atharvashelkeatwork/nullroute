package com.adshield.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.adshield.app.apps.InstalledAppsRepository
import com.adshield.app.filter.FilterListManager
import com.adshield.app.filter.FilterSyncState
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
    syncState: FilterSyncState,
    chromeSecureDnsTipVisible: Boolean,
    appsRepository: InstalledAppsRepository,
    listManager: FilterListManager,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onAutoSkipChanged: (Boolean) -> Unit,
    onAutoMuteChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismissChromeSecureDnsTip: () -> Unit,
    onAllowDomain: (String) -> Unit,
    onBlockDomain: (String) -> Unit,
    onClearLog: () -> Unit,
    onBypassChanged: (String, Boolean) -> Unit,
    onListsChanged: () -> Unit,
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = AppTab.entries

    // Remembered above the tab switcher so the WebView survives tab changes.
    val youTubeController = remember { YouTubeWebController() }
    DisposableEffect(Unit) {
        onDispose { youTubeController.destroy() }
    }

    val fullscreen = youTubeController.fullscreenView != null
    FullscreenSystemUi(fullscreen = fullscreen)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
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
                        activeRuleCount = maxOf(status.activeRuleCount, syncState.ruleCount),
                        syncing = syncState.syncing,
                        chromeSecureDnsTipVisible = chromeSecureDnsTipVisible,
                        onToggleProtection = onToggleProtection,
                        onDohPresetSelected = onDohPresetSelected,
                        onAutoStartChanged = onAutoStartChanged,
                        onAutoSkipChanged = onAutoSkipChanged,
                        onAutoMuteChanged = onAutoMuteChanged,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onDismissChromeSecureDnsTip = onDismissChromeSecureDnsTip,
                    )

                    AppTab.YOUTUBE -> YouTubeScreen(
                        accessibilityEnabled = accessibilityEnabled,
                        autoSkipEnabled = autoSkipEnabled,
                        autoMuteEnabled = autoMuteEnabled,
                        controller = youTubeController,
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
                        syncState = syncState,
                        onListsChanged = onListsChanged,
                    )
                }
            }
        }

        // Fullscreen player overlay: above the Scaffold, so it covers the
        // bottom navigation and the compact YouTube toolbar.
        youTubeController.fullscreenView?.let { fullscreenView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { fullscreenView },
            )
        }
    }

    // Registered after the tab content, so it wins over the WebView back
    // handler while a video is fullscreen.
    BackHandler(enabled = fullscreen) { youTubeController.exitFullscreen() }
}

/** Hides system bars and locks landscape while a video is fullscreen. */
@Composable
private fun FullscreenSystemUi(fullscreen: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return

    DisposableEffect(activity, fullscreen) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
