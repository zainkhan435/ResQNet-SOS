package com.resqnet.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Clean Pure-White + Soft-Lavender-Grey + Violet-to-Blue Gradient Palette
val AppBackground = Color(0xFFFAFAFD)
val CardSurface = Color(0xFFFFFFFF)
val SubtleSurface = Color(0xFFF3F4FA)
val CardBorder = Color(0xFFECEEF6)
val InkNavy = Color(0xFF1E1B4B)

val BrandPurple = Color(0xFF7C3AED)
val BrandIndigo = Color(0xFF5B4CF5)
val BrandBlue = Color(0xFF3B82F6)
val BrandSoft = Color(0xFFEDE9FE)
val BlueSoft = Color(0xFFDBEAFE)

val PrimaryGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF7C3AED), Color(0xFF4F46E5), Color(0xFF2563EB))
)
val DeepPurpleBlueGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF6D28D9), Color(0xFF4F46E5), Color(0xFF3B82F6))
)
val SoftLavenderGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFF3F0FF), Color(0xFFEBF3FE))
)

// Emergency & Semantic Status Colors (Red reserved strictly for SOS / alerts)
val SosRed = Color(0xFFEF4444)
val SosRedDeep = Color(0xFFDC2626)
val SosRedSoft = Color(0xFFFEE2E2)
val SosGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFF43F5E), Color(0xFFDC2626))
)

val ConnectedGreen = Color(0xFF10B981)
val GreenSoft = Color(0xFFD1FAE5)
val WarningAmber = Color(0xFFF59E0B)
val AmberSoft = Color(0xFFFEF3C7)

val TextPrimary = InkNavy
val TextSecondary = Color(0xFF64748B)
val TextMuted = Color(0xFF94A3B8)

// Shared compatibility aliases
val TealPrimary = BrandIndigo
val TealBright = BrandBlue
val TealSoft = BrandSoft
val ResponderSky = BrandBlue
val NavyBackground = AppBackground
val NavySurface = CardSurface
val NavySurfaceElevated = CardSurface
val NavyBorder = CardBorder
