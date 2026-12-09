package com.resqnet.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkEmergencyColorScheme = darkColorScheme(
    primary = ResponderSky,
    onPrimary = NavyBackground,
    secondary = ConnectedGreen,
    onSecondary = NavyBackground,
    tertiary = WarningAmber,
    error = SosRed,
    onError = TextPrimary,
    background = NavyBackground,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = NavyBorder
)

@Composable
fun ResQNetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkEmergencyColorScheme,
        typography = ResQNetTypography,
        content = content
    )
}
