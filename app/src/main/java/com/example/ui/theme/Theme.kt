package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CelciusNavy,
    onPrimary = CelciusSurface,
    primaryContainer = CelciusRoyalBlueLight,
    onPrimaryContainer = CelciusNavyDark,
    secondary = CelciusRoyalBlue,
    onSecondary = CelciusSurface,
    secondaryContainer = CelciusSurfaceVariant,
    onSecondaryContainer = CelciusOnSurface,
    tertiary = CelciusSuccess,
    onTertiary = CelciusSurface,
    tertiaryContainer = CelciusSuccessContainer,
    onTertiaryContainer = CelciusSuccess,
    background = CelciusBackground,
    onBackground = CelciusOnSurface,
    surface = CelciusSurface,
    onSurface = CelciusOnSurface,
    surfaceVariant = CelciusSurfaceVariant,
    onSurfaceVariant = CelciusOnSurfaceMuted,
    outline = CelciusOutline,
    error = CelciusDanger,
    onError = CelciusSurface,
    errorContainer = CelciusDangerContainer,
    onErrorContainer = CelciusDanger
)

private val DarkColorScheme = darkColorScheme(
    primary = CelciusDarkPrimary,
    onPrimary = CelciusDarkOnPrimary,
    primaryContainer = CelciusDarkPrimaryContainer,
    onPrimaryContainer = CelciusDarkOnSurface,
    secondary = CelciusRoyalBlue,
    onSecondary = CelciusSurface,
    secondaryContainer = CelciusDarkSurfaceVariant,
    onSecondaryContainer = CelciusDarkOnSurface,
    tertiary = CelciusDarkSuccess,
    onTertiary = CelciusDarkBackground,
    tertiaryContainer = CelciusDarkSuccessContainer,
    onTertiaryContainer = CelciusDarkSuccess,
    background = CelciusDarkBackground,
    onBackground = CelciusDarkOnSurface,
    surface = CelciusDarkSurface,
    onSurface = CelciusDarkOnSurface,
    surfaceVariant = CelciusDarkSurfaceVariant,
    onSurfaceVariant = CelciusDarkOnSurfaceMuted,
    outline = CelciusDarkOutline,
    error = CelciusDarkDanger,
    onError = CelciusDarkBackground,
    errorContainer = CelciusDarkDangerContainer,
    onErrorContainer = CelciusDarkDanger
)

val CelciusShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CelciusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CelciusTypography,
        shapes = CelciusShapes,
        content = content
    )
}
