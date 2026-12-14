package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BlitzFireDarkColorScheme = darkColorScheme(
    primary = BlazeOrange,
    onPrimary = Color.White,
    primaryContainer = BlazeOrangeDark,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF0A3242),
    onSecondaryContainer = ElectricCyan,
    tertiary = AmberGold,
    onTertiary = ObsidianBg,
    tertiaryContainer = Color(0xFF3E2B07),
    onTertiaryContainer = AmberGold,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = GunmetalCard,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    outlineVariant = Color(0xFF1E2738),
    error = CrimsonAlert,
    onError = Color.White,
)

private val BlitzFireShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BlitzFireTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BlitzFireDarkColorScheme,
        typography = BlitzFireTypography,
        shapes = BlitzFireShapes,
        content = content,
    )
}
