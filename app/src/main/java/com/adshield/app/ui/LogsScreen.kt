package com.adshield.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adshield.app.filter.UserRule
import com.adshield.app.filter.UserRuleSet
import com.adshield.app.log.QueryLogEntry
import com.adshield.app.log.QueryLogOutcome
import com.adshield.app.log.QueryLogStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun formatTime(timestampMillis: Long): String =
    Instant.ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .format(TIME_FORMAT)

private val OUTCOME_FILTERS = listOf<QueryLogOutcome?>(
    null,
    QueryLogOutcome.BLOCKED,
    QueryLogOutcome.ALLOWED,
    QueryLogOutcome.FAILED,
)
private val OUTCOME_LABELS = listOf("All", "Blocked", "Allowed", "Failed")

@Composable
fun LogsScreen(
    entries: List<QueryLogEntry>,
    userRules: UserRuleSet,
    onAllow: (String) -> Unit,
    onBlock: (String) -> Unit,
    onClear: () -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }

    val visible = remember(entries, search, filterIndex) {
        QueryLogStore.filter(entries, search, OUTCOME_FILTERS[filterIndex])
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Query log",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear, enabled = entries.isNotEmpty()) {
                Text("Clear")
            }
        }
        Text(
            text = "Live DNS feed from the VPN service. Allow or block a domain in one tap.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search domains") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OUTCOME_LABELS.forEachIndexed { index, label ->
                FilterChip(
                    selected = filterIndex == index,
                    onClick = { filterIndex = index },
                    label = { Text(label) },
                )
            }
        }

        Text(
            text = "${visible.size} of ${entries.size} queries",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (visible.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (entries.isEmpty()) {
                                "No DNS queries yet"
                            } else {
                                "No matching queries"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (entries.isEmpty()) {
                                "Start protection to see the live feed."
                            } else {
                                "Try a different search or filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(visible, key = { it.id }) { entry ->
                LogRow(
                    entry = entry,
                    userRule = userRules.ruleFor(entry.domain),
                    onAllow = onAllow,
                    onBlock = onBlock,
                )
            }
        }
    }
}

@Composable
private fun LogRow(
    entry: QueryLogEntry,
    userRule: UserRule?,
    onAllow: (String) -> Unit,
    onBlock: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.domain,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatTime(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val color = when (entry.outcome) {
                    QueryLogOutcome.BLOCKED -> MaterialTheme.colorScheme.error
                    QueryLogOutcome.ALLOWED -> MaterialTheme.colorScheme.primary
                    QueryLogOutcome.FAILED -> MaterialTheme.colorScheme.tertiary
                }
                Text(
                    text = entry.outcome.name.lowercase().replaceFirstChar(Char::uppercase),
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onAllow(entry.domain) }) { Text("Allow") }
                TextButton(onClick = { onBlock(entry.domain) }) { Text("Block") }
            }

            when (userRule) {
                UserRule.ALLOWED -> Text(
                    text = "User-allowlisted",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                UserRule.BLOCKED -> Text(
                    text = "User-blocklisted",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                null -> Unit
            }

            if (entry.detail != null) {
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
