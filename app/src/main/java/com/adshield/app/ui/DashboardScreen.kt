package com.adshield.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.adshield.app.R
import com.adshield.app.upstream.DohPreset
import com.adshield.app.vpn.VpnStatus
import java.util.Locale

@Composable
fun DashboardScreen(
    status: VpnStatus,
    privateDnsActive: Boolean,
    dohPreset: DohPreset,
    autoStartOnBoot: Boolean,
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    activeRuleCount: Int,
    syncing: Boolean,
    chromeSecureDnsTipVisible: Boolean,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onAutoSkipChanged: (Boolean) -> Unit,
    onAutoMuteChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismissChromeSecureDnsTip: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(text = "AdShield", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "System-wide DNS protection",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { ProtectionHero(status = status, onToggle = onToggleProtection) }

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
                StatCard(
                    "Blocked",
                    formatCount(status.blockedQueries),
                    Modifier.weight(1f),
                )
                StatCard(
                    "Allowed",
                    formatCount(status.allowedQueries),
                    Modifier.weight(1f),
                )
                StatCard(
                    "Active rules",
                    formatCount(activeRuleCount.toLong()),
                    Modifier.weight(1f),
                )
            }
        }

        if (syncing) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Syncing filter lists…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else if (status.failedQueries > 0) {
            item {
                Text(
                    text = "${formatCount(status.failedQueries)} upstream failures",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }

        item { SectionTitle("DNS upstream") }
        item { DohPresetSelector(selected = dohPreset, onSelected = onDohPresetSelected) }

        item { SectionTitle("Status") }

        if (!privateDnsActive) {
            item {
                ExpandableStatusCard(
                    title = "Private DNS",
                    status = "Off · local filtering active",
                    statusColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "Android Private DNS sends lookups straight to a remote " +
                            "resolver and bypasses the VPN's DNS filtering. Keep it on " +
                            "Automatic (or Off) while AdShield is protecting you.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (chromeSecureDnsTipVisible) {
            item { ChromeSecureDnsTip(onDismiss = onDismissChromeSecureDnsTip) }
        }

        item {
            ExpandableStatusCard(
                title = "YouTube Auto-Skip",
                status = buildString {
                    append(if (autoSkipEnabled) "Skip ON" else "Skip OFF")
                    append(" · ")
                    append(if (autoMuteEnabled) "Mute ON" else "Mute OFF")
                    append(" · ")
                    append(if (accessibilityEnabled) "Service ON" else "Service OFF")
                },
                statusColor = if (accessibilityEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                SwitchRow(
                    title = "Auto-skip ads",
                    subtitle = "Clicks Skip as soon as the button appears",
                    checked = autoSkipEnabled,
                    onCheckedChange = onAutoSkipChanged,
                )
                SwitchRow(
                    title = "Auto-mute ads",
                    subtitle = "Mutes during an ad and restores your exact volume",
                    checked = autoMuteEnabled,
                    onCheckedChange = onAutoMuteChanged,
                )
                Text(
                    text = if (accessibilityEnabled) {
                        "Accessibility service is enabled for YouTube only."
                    } else {
                        "Enable the Accessibility service to use Auto-Skip."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onOpenAccessibilitySettings) {
                    Text("Accessibility settings")
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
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
private fun ProtectionHero(status: VpnStatus, onToggle: () -> Unit) {
    val label = when {
        status.paused -> "PAUSED"
        status.running -> "ON"
        else -> "OFF"
    }
    val accent = when {
        status.paused -> MaterialTheme.colorScheme.tertiary
        status.running -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val subtitle = when {
        status.paused -> "Filtering is paused; tap to resume"
        status.running -> "Blocking ads and trackers for every app"
        else -> "Tap the shield to protect every app"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.10f))
                .border(2.dp, accent, CircleShape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = "Toggle protection",
                tint = accent,
                modifier = Modifier.size(64.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = "Protection $label", style = MaterialTheme.typography.titleLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChromeSecureDnsTip(onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(
                    text = "Chrome Secure DNS",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = "Chrome can bypass AdShield's DNS filtering when its own secure " +
                    "DNS is on. In Chrome open Settings → Privacy and security and turn " +
                    "off “Use secure DNS”.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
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

private fun formatCount(value: Long): String =
    String.format(Locale.US, "%,d", value)
