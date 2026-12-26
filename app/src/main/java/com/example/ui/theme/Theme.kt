package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RailLightColors = lightColorScheme(
    primary = RailNavy,
    onPrimary = Color.White,
    primaryContainer = RailSkyContainer,
    onPrimaryContainer = RailOnSky,
    secondary = SignalCrimson,
    onSecondary = Color.White,
    secondaryContainer = SignalCrimsonSoft,
    onSecondaryContainer = SignalCrimson,
    tertiary = TrackEmerald,
    onTertiary = Color.White,
    tertiaryContainer = TrackEmeraldSoft,
    onTertiaryContainer = TrackEmerald,
    background = AlabasterBg,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkSecondary,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = SignalCrimson,
    errorContainer = SignalCrimsonSoft,
    onErrorContainer = SignalCrimson,
)

private val RailDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF06213F),
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFD7E7FF),
    secondary = SignalCrimsonLight,
    onSecondary = Color(0xFF690005),
    secondaryContainer = Color(0xFF5A1D1B),
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = Color(0xFF7ADBA7),
    onTertiary = Color(0xFF003820),
    tertiaryContainer = Color(0xFF0F4D30),
    onTertiaryContainer = Color(0xFFC2F5DA),
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
)

private val RailShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun RailGrabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) RailDarkColors else RailLightColors,
        typography = RailTypography,
        shapes = RailShapes,
        content = content,
    )
}
