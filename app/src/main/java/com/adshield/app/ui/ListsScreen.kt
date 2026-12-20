package com.adshield.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import com.adshield.app.filter.FilterListManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun ListsScreen(
    manager: FilterListManager,
    onListsChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(manager.preferences.enabledIds) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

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

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${enabled.size} enabled",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            Button(
                enabled = !busy && enabled.isNotEmpty(),
                onClick = {
                    scope.launch {
                        busy = true
                        val results = manager.update(enabled)
                        message = if (results.isEmpty()) {
                            "Enable a list first"
                        } else {
                            results.joinToString("\n") { result ->
                                "${result.source.name}: " + if (result.success) {
                                    "${result.ruleCount} rules"
                                } else {
                                    result.message
                                }
                            }
                        }
                        busy = false
                        if (results.any { it.success }) onListsChanged()
                    }
                },
            ) {
                Text(if (busy) "Updating…" else "Update now")
            }
        }

        message?.let {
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

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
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
                            }
                            Switch(
                                checked = source.id in enabled,
                                onCheckedChange = { checked ->
                                    enabled = if (checked) {
                                        enabled + source.id
                                    } else {
                                        enabled - source.id
                                    }
                                    manager.setEnabled(source.id, checked)
                                },
                            )
                        }
                        Text(
                            text = if (updated == 0L) {
                                "Never updated"
                            } else {
                                "Updated ${formatDate(updated)} · $ruleCount rules"
                            },
                            style = MaterialTheme.typography.labelSmall,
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
