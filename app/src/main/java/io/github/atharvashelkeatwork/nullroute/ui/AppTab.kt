package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

/** Bottom-navigation destinations: status · logs · apps · lists. */
enum class AppTab(val label: String, val icon: ImageVector) {
    STATUS("status", Icons.Filled.Home),
    LOGS("logs", Icons.Filled.Search),
    APPS("apps", Icons.Filled.Menu),
    LISTS("lists", Icons.AutoMirrored.Filled.List),
}
