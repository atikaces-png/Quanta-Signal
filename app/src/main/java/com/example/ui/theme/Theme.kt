package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val QuantDarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = ObsidianVoid,
    primaryContainer = SignalEmeraldDim,
    onPrimaryContainer = SignalEmerald,
    secondary = SignalCyan,
    onSecondary = ObsidianVoid,
    secondaryContainer = SignalCyanDim,
    onSecondaryContainer = SignalCyan,
    tertiary = QuantGold,
    onTertiary = ObsidianVoid,
    tertiaryContainer = QuantGoldDim,
    onTertiaryContainer = QuantGold,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = TextMuted.copy(alpha = 0.35f),
    error = BearishCrimson,
    onError = TextPrimary,
    errorContainer = BearishCrimsonDim,
    onErrorContainer = BearishCrimson
)

val QuantShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun QuantSignalTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = QuantDarkColorScheme,
        typography = QuantTypography,
        shapes = QuantShapes,
        content = content
    )
}
