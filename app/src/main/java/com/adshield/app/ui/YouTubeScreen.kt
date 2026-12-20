package com.adshield.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun YouTubeScreen(
    accessibilityEnabled: Boolean,
    autoSkipEnabled: Boolean,
    autoMuteEnabled: Boolean,
    onAutoSkipChanged: (Boolean) -> Unit,
    onAutoMuteChanged: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "YouTube", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Companion controls for the official YouTube app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Official app automation",
                    style = MaterialTheme.typography.titleMedium,
                )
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
                        Text("Open settings")
                    }
                }

                if (!accessibilityEnabled) {
                    Text(
                        text = "Enable AdShield's YouTube accessibility service so auto-skip " +
                            "and auto-mute can work in the official app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Ad-free YouTube tab",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "The built-in ad-free player is not available in this build yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
