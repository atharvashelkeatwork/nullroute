package io.github.atharvashelkeatwork.nullroute.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.atharvashelkeatwork.nullroute.R

/**
 * nullroute design system.
 *
 * Two flat palettes (Dark TUI / Light Paper) from DESIGN.md, JetBrains Mono
 * everywhere, sharp 4dp/6dp geometry and hairline borders. No gradients,
 * shadows or glow: the terminal look is carried by contrast and spacing.
 */

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Extra tokens that Material's ColorScheme does not model directly. */
data class NullRouteTokens(
    val accentActive: Color,
    val accentBlocked: Color,
    val accentWarn: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val surfaceElevated: Color,
    val inkMuted: Color,
)

private val DarkTokens = NullRouteTokens(
    accentActive = Color(0xFF30D158),
    accentBlocked = Color(0xFFFF453A),
    accentWarn = Color(0xFFFF9F0A),
    hairline = Color(0xFF343030),
    hairlineStrong = Color(0xFF4A4545),
    surfaceElevated = Color(0xFF2A2626),
    inkMuted = Color(0xFF6E6B6B),
)

private val LightTokens = NullRouteTokens(
    accentActive = Color(0xFF1E8E3E),
    accentBlocked = Color(0xFFD93025),
    accentWarn = Color(0xFFD97706),
    hairline = Color(0xFFE2DFDF),
    hairlineStrong = Color(0xFFC9C5C5),
    surfaceElevated = Color(0xFFEAE7E7),
    inkMuted = Color(0xFF8E8B8B),
)

val LocalNullRouteTokens = staticCompositionLocalOf { DarkTokens }

private val DarkColors = darkColorScheme(
    primary = Color(0xFF30D158),
    onPrimary = Color(0xFF00210A),
    primaryContainer = Color(0xFF0D3B1C),
    onPrimaryContainer = Color(0xFFB8F5C8),
    secondary = Color(0xFF9A9898),
    onSecondary = Color(0xFF201D1D),
    secondaryContainer = Color(0xFF2A2626),
    onSecondaryContainer = Color(0xFFFDFCFC),
    tertiary = Color(0xFFFF9F0A),
    onTertiary = Color(0xFF2B1600),
    tertiaryContainer = Color(0xFF3D2700),
    onTertiaryContainer = Color(0xFFFFDDB0),
    background = Color(0xFF181616),
    onBackground = Color(0xFFFDFCFC),
    surface = Color(0xFF201D1D),
    onSurface = Color(0xFFFDFCFC),
    surfaceVariant = Color(0xFF2A2626),
    onSurfaceVariant = Color(0xFF9A9898),
    outline = Color(0xFF343030),
    outlineVariant = Color(0xFF4A4545),
    error = Color(0xFFFF453A),
    onError = Color(0xFF2B0000),
    errorContainer = Color(0xFF3D0A08),
    onErrorContainer = Color(0xFFFFD6D2),
    inverseSurface = Color(0xFFFDFCFC),
    inverseOnSurface = Color(0xFF201D1D),
    inversePrimary = Color(0xFF1E8E3E),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E8E3E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5F5DE),
    onPrimaryContainer = Color(0xFF05210F),
    secondary = Color(0xFF656363),
    onSecondary = Color(0xFFFDFCFC),
    secondaryContainer = Color(0xFFEAE7E7),
    onSecondaryContainer = Color(0xFF201D1D),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE8C7),
    onTertiaryContainer = Color(0xFF2B1600),
    background = Color(0xFFFDFCFC),
    onBackground = Color(0xFF201D1D),
    surface = Color(0xFFF4F2F2),
    onSurface = Color(0xFF201D1D),
    surfaceVariant = Color(0xFFEAE7E7),
    onSurfaceVariant = Color(0xFF656363),
    outline = Color(0xFFE2DFDF),
    outlineVariant = Color(0xFFC9C5C5),
    error = Color(0xFFD93025),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE4E2),
    onErrorContainer = Color(0xFF3D0A08),
    inverseSurface = Color(0xFF201D1D),
    inverseOnSurface = Color(0xFFFDFCFC),
    inversePrimary = Color(0xFF30D158),
    scrim = Color(0xFF000000),
)

private val BaseTypography = Typography()

/** JetBrains Mono everywhere; headings tighten tracking like the wordmark. */
val NullRouteTypography = Typography(
    displayLarge = BaseTypography.displayLarge.mono(),
    displayMedium = BaseTypography.displayMedium.mono(),
    displaySmall = BaseTypography.displaySmall.mono(),
    headlineLarge = BaseTypography.headlineLarge.mono(),
    headlineMedium = BaseTypography.headlineMedium.mono(),
    headlineSmall = BaseTypography.headlineSmall.mono(),
    titleLarge = BaseTypography.titleLarge.mono(FontWeight.Bold),
    titleMedium = BaseTypography.titleMedium.mono(FontWeight.Medium),
    titleSmall = BaseTypography.titleSmall.mono(FontWeight.Medium),
    bodyLarge = BaseTypography.bodyLarge.mono(),
    bodyMedium = BaseTypography.bodyMedium.mono(),
    bodySmall = BaseTypography.bodySmall.mono(),
    labelLarge = BaseTypography.labelLarge.mono(FontWeight.Medium),
    labelMedium = BaseTypography.labelMedium.mono(FontWeight.Medium),
    labelSmall = BaseTypography.labelSmall.mono(),
)

private fun androidx.compose.ui.text.TextStyle.mono(
    weight: FontWeight? = null,
) = copy(fontFamily = JetBrainsMono, fontWeight = weight ?: fontWeight)

val NullRouteShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(6.dp),
)

@Composable
fun NullRouteTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    CompositionLocalProvider(
        LocalNullRouteTokens provides if (dark) DarkTokens else LightTokens,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = NullRouteTypography,
            shapes = NullRouteShapes,
            content = content,
        )
    }
}
