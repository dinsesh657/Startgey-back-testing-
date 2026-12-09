package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DqrDarkColorScheme = darkColorScheme(
    primary = QuantCyan,
    onPrimary = ObsidianBg,
    primaryContainer = QuantCyanMuted,
    onPrimaryContainer = TextPrimary,
    secondary = QuantEmerald,
    onSecondary = ObsidianBg,
    secondaryContainer = QuantEmeraldMuted,
    onSecondaryContainer = QuantEmerald,
    tertiary = QuantViolet,
    onTertiary = ObsidianBg,
    tertiaryContainer = QuantVioletMuted,
    onTertiaryContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceElevatedHighest,
    outline = OutlineSubtle,
    outlineVariant = OutlineBright,
    error = QuantCrimson,
    onError = ObsidianBg,
    errorContainer = QuantCrimsonMuted,
    onErrorContainer = QuantCrimson
)

val DqrShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun DqrTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DqrDarkColorScheme,
        typography = DqrTypography,
        shapes = DqrShapes,
        content = content
    )
}
