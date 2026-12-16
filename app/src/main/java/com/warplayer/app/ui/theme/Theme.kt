package com.warplayer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BgDark = Color(0xFF0E1016)
val SurfaceDark = Color(0xFF151922)
val SurfaceCard = Color(0xFF1C212D)
val SurfaceElevated = Color(0xFF252B3B)
val GlassSurface = Color(0xCC181D28)
val BorderSubtle = Color(0x14FFFFFF)
val BorderMedium = Color(0x26FFFFFF)
val AccentOrange = Color(0xFFFF6B2B)
val AccentAmber = Color(0xFFFFB347)
val AccentVault = Color(0xFF8B5CF6)
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF9AA3B2)
val DangerRed = Color(0xFFEF4444)

private val WarPlayerDarkScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1F14),
    onPrimaryContainer = Color(0xFFFFD8C8),
    secondary = AccentAmber,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF382A14),
    onSecondaryContainer = Color(0xFFFFE5BE),
    tertiary = AccentVault,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF2A1E47),
    onTertiaryContainer = Color(0xFFE6DCFF),
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color(0xFF0A0C10),
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = Color(0xFF2E3548),
    outline = BorderMedium,
    outlineVariant = BorderSubtle,
    error = DangerRed,
    onError = Color.White
)

private val WarPlayerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val WarPlayerTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp
    )
)

@Composable
fun WarPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WarPlayerDarkScheme,
        shapes = WarPlayerShapes,
        typography = WarPlayerTypography,
        content = content
    )
}

