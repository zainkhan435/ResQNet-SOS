package com.resqnet.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ResQNetLightColorScheme = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    primaryContainer = BrandSoft,
    onPrimaryContainer = BrandPurple,
    secondary = BrandBlue,
    onSecondary = Color.White,
    secondaryContainer = BlueSoft,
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
        colorScheme = ResQNetLightColorScheme,
        typography = ResQNetTypography,
        content = content
    )
}
