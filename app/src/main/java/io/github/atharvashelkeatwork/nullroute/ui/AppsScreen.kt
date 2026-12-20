package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.atharvashelkeatwork.nullroute.apps.AppIconLoader
import io.github.atharvashelkeatwork.nullroute.apps.AppListFilter
import io.github.atharvashelkeatwork.nullroute.apps.InstalledApp
import io.github.atharvashelkeatwork.nullroute.apps.InstalledAppsRepository

@Composable
fun AppsScreen(
    repository: InstalledAppsRepository,
    bypassedPackages: Set<String>,
    onBypassChanged: (String, Boolean) -> Unit,
) {
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by rememberSaveable { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val iconLoader = remember(context) { AppIconLoader(context) }

    LaunchedEffect(refreshKey) {
        loading = true
        apps = repository.loadLaunchableApps()
        loading = false
    }

    val filtered = remember(apps, search) { AppListFilter.filter(apps, search) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Per-app bypass",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { refreshKey++ }, enabled = !loading) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh app list")
            }
        }
        Text(
            text = "Excluded apps use the normal network and are never filtered. " +
                "Use this for banking, UPI or work apps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search apps") },
            singleLine = true,
        )

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Text(
                text = "${filtered.size} apps · ${bypassedPackages.size} bypassed",
                style = MaterialTheme.typography.labelSmall.tnum(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(
                    items = filtered,
                    key = { it.packageName },
                    contentType = { "app-row" },
                ) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppIcon(loader = iconLoader, packageName = app.packageName)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = app.packageName + if (app.isSystemApp) " · system" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = app.packageName in bypassedPackages,
                            onCheckedChange = { checked ->
                                if (checked) haptics.toggleOn() else haptics.toggleOff()
                                onBypassChanged(app.packageName, checked)
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

/**
 * Icons are fetched asynchronously from the [AppIconLoader] cache; nothing is
 * decoded inside LazyColumn composition.
 */
@Composable
private fun AppIcon(loader: AppIconLoader, packageName: String) {
    var icon by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        icon = loader.load(packageName, sizePx = 96)
    }

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        icon?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
