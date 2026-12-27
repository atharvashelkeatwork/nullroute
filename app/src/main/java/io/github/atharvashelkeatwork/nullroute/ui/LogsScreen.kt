package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.atharvashelkeatwork.nullroute.filter.UserRule
import io.github.atharvashelkeatwork.nullroute.filter.UserRuleSet
import io.github.atharvashelkeatwork.nullroute.log.QueryLogEntry
import io.github.atharvashelkeatwork.nullroute.log.QueryLogOutcome
import io.github.atharvashelkeatwork.nullroute.log.QueryLogStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun formatTime(timestampMillis: Long): String =
    Instant.ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .format(TIME_FORMAT)

private enum class LogFilter(val label: String, val outcome: QueryLogOutcome?) {
    ALL("ALL", null),
    BLOCKED("BLOCKED", QueryLogOutcome.BLOCKED),
    ALLOWED("ALLOWED", QueryLogOutcome.ALLOWED),
}

@Composable
fun LogsScreen(
    entriesFlow: StateFlow<List<QueryLogEntry>>,
    userRules: UserRuleSet,
    onAllow: (String) -> Unit,
    onBlock: (String) -> Unit,
    onClearDomain: (String) -> Unit,
    onClear: () -> Unit,
) {
    val entries by entriesFlow.collectAsState()
    var searchInput by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }

    // 150ms debounce keeps the feed smooth while typing.
    LaunchedEffect(searchInput) {
        if (searchInput != search) {
            delay(150)
            search = searchInput
        }
    }

    val filter = LogFilter.entries[filterIndex]
    val visible = remember(entries, search, filterIndex) {
        QueryLogStore.filter(entries, search, filter.outcome)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    fun applyRule(domain: String, allow: Boolean, previous: UserRule?) {
        haptics.confirm()
        if (allow) onAllow(domain) else onBlock(domain)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "${if (allow) "Allowed" else "Blocked"} $domain",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                when (previous) {
                    UserRule.ALLOWED -> onAllow(domain)
                    UserRule.BLOCKED -> onBlock(domain)
                    null -> onClearDomain(domain)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                text = "Live DNS feed from the tunnel. Allow or block a domain in one tap.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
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
                LogFilter.entries.forEachIndexed { index, item ->
                    TerminalPill(
                        text = item.label,
                        selected = filterIndex == index,
                        onClick = { filterIndex = index },
                    )
                }
            }

            Text(
                text = "${visible.size} of ${entries.size} queries",
                style = MaterialTheme.typography.labelSmall.tnum(),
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
                items(
                    items = visible,
                    key = { it.id },
                    contentType = { "query-log-row" },
                ) { entry ->
                    // One lookup per row, shared by the badge and both actions.
                    val rule = remember(entry.domain, userRules) { userRules.ruleFor(entry.domain) }
                    LogRow(
                        entry = entry,
                        userRule = rule,
                        onAllow = { applyRule(entry.domain, allow = true, previous = rule) },
                        onBlock = { applyRule(entry.domain, allow = false, previous = rule) },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
private fun LogRow(
    entry: QueryLogEntry,
    userRule: UserRule?,
    onAllow: () -> Unit,
    onBlock: () -> Unit,
) {
    val outcomeColor = when (entry.outcome) {
        QueryLogOutcome.BLOCKED -> MaterialTheme.colorScheme.error
        QueryLogOutcome.ALLOWED -> MaterialTheme.colorScheme.primary
        QueryLogOutcome.FAILED -> MaterialTheme.colorScheme.tertiary
    }

    HairlineCard {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.domain,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatTime(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall.tnum(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusDot(outcomeColor)
                Text(
                    text = entry.outcome.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = outcomeColor,
                    modifier = Modifier.weight(1f),
                )
                ActionPill(
                    text = "ALLOW",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = onAllow,
                )
                ActionPill(
                    text = "BLOCK",
                    color = MaterialTheme.colorScheme.error,
                    onClick = onBlock,
                )
            }

            when (userRule) {
                UserRule.ALLOWED -> Text(
                    text = "user-allowlisted",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                UserRule.BLOCKED -> Text(
                    text = "user-blocklisted",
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

@Composable
private fun ActionPill(text: String, color: Color, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
