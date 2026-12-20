package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.atharvashelkeatwork.nullroute.R
import io.github.atharvashelkeatwork.nullroute.upstream.DohPreset
import io.github.atharvashelkeatwork.nullroute.vpn.VpnStatus
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    status: VpnStatus,
    privateDnsActive: Boolean,
    dohPreset: DohPreset,
    autoStartOnBoot: Boolean,
    themeMode: ThemeMode,
    activeRuleCount: Int,
    syncing: Boolean,
    chromeSecureDnsTipVisible: Boolean,
    onToggleProtection: () -> Unit,
    onDohPresetSelected: (DohPreset) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onCycleTheme: () -> Unit,
    onDismissChromeSecureDnsTip: () -> Unit,
) {
    val haptics = rememberHaptics()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DashboardTopBar(themeMode = themeMode, onCycleTheme = onCycleTheme)
        }

        item { ProtectionHero(status = status, onToggle = onToggleProtection) }

        if (privateDnsActive) {
            item {
                WarningCard(
                    "Private DNS is enabled. It bypasses nullroute's local filtering; " +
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
        if (status.paused && !status.captivePortalActive) {
            item {
                WarningCard(
                    "Protection is paused (${status.pauseReason?.name?.lowercase() ?: "unknown"}).",
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
            ) {
                StatStrip(
                    blocked = status.blockedQueries,
                    allowed = status.allowedQueries,
                    rules = activeRuleCount,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (syncing) {
            item {
                HairlineCard {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Syncing filter lists…",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatCount(activeRuleCount.toLong()) + " rules",
                                style = MaterialTheme.typography.labelSmall.tnum(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else if (status.failedQueries > 0) {
            item {
                Text(
                    text = "${formatCount(status.failedQueries)} upstream failures",
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }

        item { SectionTitle("upstream doh") }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DohPreset.entries.forEach { preset ->
                    TerminalPill(
                        text = preset.ipAddress,
                        selected = preset == dohPreset,
                        onClick = {
                            haptics.tick()
                            onDohPresetSelected(preset)
                        },
                    )
                }
                Text(
                    text = dohPreset.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(start = 4.dp),
                )
            }
        }

        item { SectionTitle("guardrails") }

        item {
            ExpandableStatusCard(
                title = "Private DNS",
                status = if (privateDnsActive) {
                    "ON · bypassing local filter"
                } else {
                    "OFF · local filtering active"
                },
                statusColor = if (privateDnsActive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            ) {
                Text(
                    text = "Android Private DNS sends lookups straight to a remote " +
                        "resolver and bypasses the VPN's DNS filtering. Keep it on " +
                        "Automatic (or Off) while nullroute is protecting you.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (chromeSecureDnsTipVisible) {
            item { ChromeSecureDnsTip(onDismiss = onDismissChromeSecureDnsTip) }
        }

        item {
            HairlineCard {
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

@Composable
private fun DashboardTopBar(themeMode: ThemeMode, onCycleTheme: () -> Unit) {
    val haptics = rememberHaptics()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_nullroute),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row {
            Text(
                text = "null",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.03).em,
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
            )
            Text(
                text = "route",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.03).em,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.clickable {
                haptics.tick()
                onCycleTheme()
            },
        ) {
            Text(
                text = themeMode.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ProtectionHero(status: VpnStatus, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    var pendingRunning by remember { mutableStateOf<Boolean?>(null) }

    // The service status is authoritative: drop the optimistic state on change.
    LaunchedEffect(status.running, status.paused) { pendingRunning = null }
    // Safety valve so a dismissed consent dialog can never leave the hero stuck.
    LaunchedEffect(pendingRunning) {
        if (pendingRunning != null) {
            delay(2_500)
            pendingRunning = null
        }
    }

    val running = pendingRunning ?: status.running
    val paused = pendingRunning == null && status.paused
    val captive = pendingRunning == null && status.captivePortalActive

    val accent = when {
        captive || paused -> MaterialTheme.colorScheme.tertiary
        running -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLine = when {
        captive -> "▲ PAUSED · captive portal"
        paused -> "▲ PAUSED · ${status.pauseReason?.name?.lowercase() ?: "paused"}"
        running -> "● ACTIVE · 0.0.0.0 sinkhole"
        else -> "○ STANDBY · tap to activate"
    }
    val subtitle = when {
        captive -> "Waiting for the network to validate"
        paused -> "Tap to resume filtering"
        running -> "Blocking ads and trackers for every app"
        else -> "One tunnel, every app, DNS only"
    }

    HairlineCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(accent.copy(alpha = 0.10f))
                    .border(1.dp, accent, MaterialTheme.shapes.medium)
                    .clickable {
                        val turningOn = paused || !running
                        pendingRunning = turningOn
                        if (turningOn) haptics.toggleOn() else haptics.toggleOff()
                        onToggle()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nullroute),
                    contentDescription = "Toggle protection",
                    tint = accent,
                    modifier = Modifier.size(56.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = statusLine,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatStrip(
    blocked: Long,
    allowed: Long,
    rules: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricCell(
                label = "blocked",
                value = formatCount(blocked),
                valueColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricCell(
                label = "allowed",
                value = formatCount(allowed),
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricCell(
                label = "rules",
                value = formatCount(rules.toLong()),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(36.dp)
            .background(MaterialTheme.colorScheme.outline),
    )
}

@Composable
private fun ChromeSecureDnsTip(onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                )
                Text(
                    text = "Chrome Secure DNS",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                text = "Chrome can bypass nullroute's DNS filtering when its own secure " +
                    "DNS is on. In Chrome open Settings → Privacy and security and turn " +
                    "off “Use secure DNS”.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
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

private fun formatCount(value: Long): String =
    String.format(Locale.US, "%,d", value)
