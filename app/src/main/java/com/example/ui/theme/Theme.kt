package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SignSafeEditorialColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = OnChampagneDark,
    primaryContainer = ChampagneContainer,
    onPrimaryContainer = OnChampagneContainer,
    secondary = ChampagneBright,
    onSecondary = OnChampagneDark,
    secondaryContainer = ElevatedCardSurface,
    onSecondaryContainer = IvoryPrimary,
    tertiary = RiskCaution,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = IvoryPrimary,
    surface = SlateSurface,
    onSurface = IvoryPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = IvorySecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = ElevatedCardSurface,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = RiskHigh,
    onError = IvoryPrimary,
    errorContainer = RiskHighBg,
    onErrorContainer = IvoryPrimary
)

val SignSafeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun SignSafeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SignSafeEditorialColorScheme,
        typography = SignSafeTypography,
        shapes = SignSafeShapes,
        content = content
    )
}
