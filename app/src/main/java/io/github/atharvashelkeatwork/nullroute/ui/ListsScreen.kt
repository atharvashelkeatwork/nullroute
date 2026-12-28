package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.atharvashelkeatwork.nullroute.filter.FilterListManager
import io.github.atharvashelkeatwork.nullroute.filter.FilterSyncState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun ListsScreen(
    manager: FilterListManager,
    syncState: FilterSyncState,
    onListsChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var enabled by remember { mutableStateOf(manager.preferences.enabledIds) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "Filter lists", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Remote lists refresh every 24 hours in the background. " +
                "A failed download keeps the previous rules active.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Why these lists? The defaults (HaGeZi Multi PRO + OISD Big) already " +
                "cover most rules between them. The optional lists overlap them heavily " +
                "and are deduplicated, so enabling everything adds few new domains — " +
                "see each list's note below. The bundled lists always stay active as a " +
                "fallback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${enabled.size} enabled",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = "${formatNumber(syncState.ruleCount)} rules active",
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                enabled = !syncState.syncing && enabled.isNotEmpty(),
                onClick = {
                    scope.launch {
                        val results = manager.update(enabled)
                        if (results.any { it.success }) onListsChanged()
                    }
                },
            ) {
                Text(if (syncState.syncing) "Updating…" else "Update now")
            }
        }

        if (syncState.syncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        syncState.message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(manager.sources(), key = { it.id }) { source ->
                val updated = manager.preferences.lastUpdated(source.id)
                val ruleCount = manager.preferences.ruleCount(source.id)

                HairlineCard {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.name,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = source.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = source.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = source.id in enabled,
                                onCheckedChange = { checked ->
                                    if (checked) haptics.toggleOn() else haptics.toggleOff()
                                    enabled = if (checked) {
                                        enabled + source.id
                                    } else {
                                        enabled - source.id
                                    }
                                    manager.setEnabled(source.id, checked)
                                    onListsChanged()
                                },
                            )
                        }
                        Text(
                            text = if (updated == 0L) {
                                "Never updated"
                            } else {
                                "Updated ${formatDate(updated)} · ${formatNumber(ruleCount)} rules"
                            },
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatDate(timestampMillis: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMillis))

private fun formatNumber(value: Int): String =
    String.format(Locale.US, "%,d", value)
