package com.app.presentation.theme

import androidx.compose.ui.graphics.Color

/**
 * Цветовая палитра дизайн-системы Interior AI «Deep Tech Noir» v8.0.
 * Все значения экспортированы из [design/shared/design-tokens.js].
 */
object AppColors {
    // Brand accents
    val AccentPrimary = Color(0xFFE94560)
    val AccentSecondary = Color(0xFFFF6B6B)
    val AccentPrimaryHover = Color(0xFFD13A52)
    val AccentPrimaryPressed = Color(0xFFB83045)

    // Surfaces (Deep Tech Noir)
    val Background = Color(0xFF141313)
    val Surface = Color(0xFF141313)
    val SurfaceDim = Color(0xFF141313)
    val SurfaceBright = Color(0xFF3A3939)
    val SurfaceMuted = Color(0xFF0A0A0A)
    val SurfaceContainerLowest = Color(0xFF0E0E0E)
    val SurfaceContainerLow = Color(0xFF1C1B1B)
    val SurfaceContainer = Color(0xFF201F1F)
    val SurfaceContainerHigh = Color(0xFF2A2A2A)
    val SurfaceContainerHighest = Color(0xFF353434)

    // Text
    val Primary = Color(0xFFFFFFFF)
    val OnSurface = Color(0xFFE5E2E1)
    val OnSurfaceVariant = Color(0xFFC4C7C8)
    val TextSecondary = Color(0xFFA3A3A3)

    // Borders
    val BorderSubtle = Color(0xFF262626)
    val Outline = Color(0xFF8E9192)
    val OutlineVariant = Color(0xFF444748)

    // Status
    val StatusError = Color(0xFFFF4D4D)
    val StatusSuccess = Color(0xFF00E676)
    val StatusWarning = Color(0xFFFFB300)

    // Errors (M3)
    val Error = Color(0xFFFFB4AB)
    val ErrorContainer = Color(0xFF93000A)
    val OnError = Color(0xFF690005)
    val OnErrorContainer = Color(0xFFFFDAD6)
}
