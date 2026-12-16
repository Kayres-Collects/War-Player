package com.warplayer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF101218)
val SurfaceDark = Color(0xFF171B24)
val SurfaceCard = Color(0xFF1F2430)
val SurfaceElevated = Color(0xFF282E3D)
val AccentOrange = Color(0xFFFF6B2B)
val AccentAmber = Color(0xFFFFB347)
val AccentVault = Color(0xFF8B5CF6)
val TextPrimary = Color(0xFFF3F4F6)
val TextSecondary = Color(0xFF9CA3AF)
val DangerRed = Color(0xFFEF4444)

private val WarPlayerDarkScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.White,
    secondary = AccentAmber,
    onSecondary = Color.Black,
    tertiary = AccentVault,
    onTertiary = Color.White,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = DangerRed,
    onError = Color.White
)

@Composable
fun WarPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WarPlayerDarkScheme,
        content = content
    )
}
