package com.adshield.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA8F2D0),
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF1B7F79),
    tertiary = Color(0xFF6B5E00),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FDDB4),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF00513C),
    onPrimaryContainer = Color(0xFFA8F2D0),
    secondary = Color(0xFF7FD8D2),
    tertiary = Color(0xFFDBC65A),
)

@Composable
fun AdShieldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
