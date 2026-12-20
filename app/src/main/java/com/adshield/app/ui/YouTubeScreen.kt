package com.adshield.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun YouTubeScreen(
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    controller: YouTubeWebController,
    onAutoSkipChanged: (Boolean) -> Unit,
    onAutoMuteChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YouTube companion",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = companionSummary(
                                accessibilityEnabled = accessibilityEnabled,
                                autoSkipEnabled = autoSkipEnabled,
                                autoMuteEnabled = autoMuteEnabled,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showSettings = !showSettings }) {
                        Text(if (showSettings) "Hide" else "Settings")
                    }
                }

                if (showSettings) {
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (accessibilityEnabled) {
                                "Accessibility service enabled"
                            } else {
                                "Accessibility service disabled"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (accessibilityEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = onOpenAccessibilitySettings) {
                            Text("Accessibility settings")
                        }
                    }
                }
            }
        }

        AdFreeYouTubeScreen(
            controller = controller,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun companionSummary(
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
): String = buildString {
    append(if (autoSkipEnabled) "Skip ON" else "Skip OFF")
    append(" · ")
    append(if (autoMuteEnabled) "Mute ON" else "Mute OFF")
    append(" · ")
    append(if (accessibilityEnabled) "Service ON" else "Service OFF")
}
