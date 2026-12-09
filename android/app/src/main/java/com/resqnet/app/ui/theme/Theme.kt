package com.resqnet.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HealthcareEmergencyColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealSoft,
    onPrimaryContainer = Color(0xFF0F766E),
    secondary = ConnectedGreen,
    onSecondary = Color.White,
    secondaryContainer = GreenSoft,
    tertiary = WarningAmber,
    tertiaryContainer = AmberSoft,
    error = SosRed,
    onError = Color.White,
    errorContainer = SosRedSoft,
    background = AppBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = SubtleSurface,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder
)

@Composable
fun ResQNetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HealthcareEmergencyColorScheme,
        typography = ResQNetTypography,
        content = content
    )
}
