package com.resqnet.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Minimalist White + Light Grey + Premium Purple & Blue Gradient Palette
val AppBackground = Color(0xFFF6F7FB)
val CardSurface = Color(0xFFFFFFFF)
val SubtleSurface = Color(0xFFF1F4FA)
val CardBorder = Color(0xFFE8ECF4)

val BrandPurple = Color(0xFF6D28D9)
val BrandIndigo = Color(0xFF4F46E5)
val BrandBlue = Color(0xFF2563EB)
val BrandSoft = Color(0xFFEDE9FE)
val BlueSoft = Color(0xFFDBEAFE)

val PrimaryGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF6366F1), Color(0xFF2563EB))
)
val DeepPurpleBlueGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF5B21B6), Color(0xFF2563EB))
)
val SoftLavenderGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFEEF2FF), Color(0xFFE0F2FE))
)

// Emergency & Semantic Status Colors (Red reserved ONLY for SOS and critical alerts)
val SosRed = Color(0xFFEF4444)
val SosRedDeep = Color(0xFFDC2626)
val SosRedSoft = Color(0xFFFEE2E2)
val SosGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFEF4444), Color(0xFFDC2626))
)

val ConnectedGreen = Color(0xFF16A34A)
val GreenSoft = Color(0xFFDCFCE7)
val WarningAmber = Color(0xFFD97706)
val AmberSoft = Color(0xFFFEF3C7)

val TextPrimary = Color(0xFF0F172A)
val TextSecondary = Color(0xFF64748B)

// Semantic aliases aligned to the purple-blue system so shared components stay consistent
val TealPrimary = BrandIndigo
val TealBright = BrandBlue
val TealSoft = BrandSoft
val ResponderSky = BrandBlue
val NavyBackground = AppBackground
val NavySurface = CardSurface
val NavySurfaceElevated = CardSurface
val NavyBorder = CardBorder
