package com.adshield.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

/** Bottom-navigation destinations. */
enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Filled.Home),
    YOUTUBE("YouTube", Icons.Filled.PlayArrow),
    LOGS("Logs", Icons.Filled.Search),
    APPS("Apps", Icons.Filled.Menu),
    LISTS("Lists", Icons.AutoMirrored.Filled.List),
}
