package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Cine3DColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = ObsidianVoid,
    primaryContainer = CyanDeep,
    onPrimaryContainer = CyanSoft,
    secondary = AmberCinema,
    onSecondary = ObsidianVoid,
    secondaryContainer = AmberDeep,
    onSecondaryContainer = AmberCinema,
    tertiary = VioletLaser,
    onTertiary = TextPrimary,
    tertiaryContainer = VioletDeep,
    onTertiaryContainer = TextPrimary,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianHairline,
    outline = ObsidianHairline,
    outlineVariant = ObsidianElevated,
    error = CoralError,
    onError = ObsidianVoid
)

private val Cine3DShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Cine3DStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = Cine3DColorScheme,
        typography = Typography,
        shapes = Cine3DShapes,
        content = content
    )
}
