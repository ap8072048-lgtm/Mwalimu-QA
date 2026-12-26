package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = ZanzibarTeal,
    onPrimary = Color.White,
    primaryContainer = SeafoamContainer,
    onPrimaryContainer = OnSeafoamContainer,
    secondary = CloveAmber,
    onSecondary = Color.White,
    secondaryContainer = WarmSunContainer,
    onSecondaryContainer = OnWarmSunContainer,
    tertiary = CoralReef,
    onTertiary = Color.White,
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = OnCoralContainer,
    background = CoralSandBackground,
    onBackground = CharcoalInk,
    surface = AlabasterSurface,
    onSurface = CharcoalInk,
    surfaceVariant = MistSurfaceVariant,
    onSurfaceVariant = SlateInkVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = CoralSandBackground,
    surfaceContainer = MistSurfaceVariant,
    surfaceContainerHigh = MistSurfaceHigh,
    surfaceContainerHighest = DriftwoodOutlineVariant,
    outline = DriftwoodOutline,
    outlineVariant = DriftwoodOutlineVariant,
    error = CoralReef,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = LagoonGlow,
    onPrimary = OnLagoonGlow,
    primaryContainer = LagoonGlowContainer,
    onPrimaryContainer = SeafoamContainer,
    secondary = GoldAccentDark,
    onSecondary = OnWarmSunContainer,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = WarmSunContainer,
    tertiary = CoralDark,
    onTertiary = OnCoralContainer,
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = CoralContainer,
    background = OceanNightBackground,
    onBackground = PearlInk,
    surface = OceanNightSurface,
    onSurface = PearlInk,
    surfaceVariant = OceanNightSurfaceVariant,
    onSurfaceVariant = SeaMistInk,
    surfaceContainerLowest = OceanNightBackground,
    surfaceContainerLow = OceanNightSurface,
    surfaceContainer = OceanNightSurfaceVariant,
    surfaceContainerHigh = OceanNightSurfaceHigh,
    surfaceContainerHighest = DeepOutline,
    outline = DeepOutline,
    outlineVariant = OceanNightSurfaceHigh,
    error = CoralDark,
    onError = OnCoralContainer,
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralContainer
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MwalimuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
