package com.adshield.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adshield.app.upstream.DohPreset
import com.adshield.app.vpn.VpnStatus

@Composable
fun DashboardScreen(
    status: VpnStatus,
    privateDnsActive: Boolean,
    dohPreset: DohPreset,
    autoStartOnBoot: Boolean,
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(text = "AdShield", style = MaterialTheme.typography.headlineMedium)
        }

        item { ProtectionCard(status = status, onToggle = onToggleProtection) }

        if (privateDnsActive) {
            item {
                WarningCard(
                    "Private DNS is enabled. It bypasses AdShield's local filtering; " +
                        "set it to Automatic or Off in Android settings for full protection.",
                )
            }
        }
        if (status.captivePortalActive) {
            item {
                WarningCard(
                    "Captive portal detected. Filtering is paused until the network is validated.",
                )
            }
        }
        if (status.paused) {
            item {
                WarningCard(
                    "Protection is paused (${status.pauseReason?.name?.lowercase() ?: "unknown"}).",
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("Blocked", status.blockedQueries, Modifier.weight(1f))
                StatCard("Allowed", status.allowedQueries, Modifier.weight(1f))
                StatCard("Failed", status.failedQueries, Modifier.weight(1f))
            }
        }

        item { SectionTitle("DNS upstream") }
        item { DohPresetSelector(selected = dohPreset, onSelected = onDohPresetSelected) }

        item { SectionTitle("YouTube companion") }
        item {
            YouTubeStatusCard(
                accessibilityEnabled = accessibilityEnabled,
                autoSkipEnabled = autoSkipEnabled,
                autoMuteEnabled = autoMuteEnabled,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SwitchRow(
                        title = "Start on boot",
                        subtitle = "Restore protection after a reboot",
                        checked = autoStartOnBoot,
                        onCheckedChange = onAutoStartChanged,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtectionCard(status: VpnStatus, onToggle: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (status.running) "Protection on" else "Protection off",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = if (status.running) {
                        "DNS filtering is active for every app"
                    } else {
                        "Tap to block ads system-wide"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = status.running, onCheckedChange = { onToggle() })
        }
    }
}

@Composable
private fun DohPresetSelector(selected: DohPreset, onSelected: (DohPreset) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DohPreset.entries.forEach { preset ->
            FilterChip(
                selected = preset == selected,
                onClick = { onSelected(preset) },
                label = { Text("${preset.displayName} · ${preset.ipAddress}") },
            )
        }
    }
}

@Composable
private fun YouTubeStatusCard(
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "Official app auto-skip", style = MaterialTheme.typography.titleMedium)
            Text(
                text = buildString {
                    append(if (autoSkipEnabled) "Skip ON" else "Skip OFF")
                    append(" · ")
                    append(if (autoMuteEnabled) "Mute ON" else "Mute OFF")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = if (accessibilityEnabled) {
                    "Accessibility service is enabled"
                } else {
                    "Accessibility service is disabled"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (accessibilityEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Button(onClick = onOpenAccessibilitySettings) {
                Text("Accessibility settings")
            }
        }
    }
}
