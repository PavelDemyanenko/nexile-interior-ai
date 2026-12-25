package com.app.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Глобальная цветовая схема приложения (только тёмная тема — Deep Tech Noir).
 */
val appColorScheme = darkColorScheme(
    primary = AppColors.AccentPrimary,
    onPrimary = AppColors.Primary,
    primaryContainer = AppColors.SurfaceContainerHigh,
    onPrimaryContainer = AppColors.OnSurface,
    secondary = AppColors.AccentSecondary,
    onSecondary = AppColors.Primary,
    secondaryContainer = AppColors.SurfaceContainerHighest,
    onSecondaryContainer = AppColors.OnSurface,
    tertiary = AppColors.Primary,
    background = AppColors.Background,
    onBackground = AppColors.OnSurface,
    surface = AppColors.Surface,
    onSurface = AppColors.OnSurface,
    surfaceVariant = AppColors.SurfaceContainerLow,
    onSurfaceVariant = AppColors.OnSurfaceVariant,
    surfaceTint = AppColors.AccentPrimary,
    inverseSurface = AppColors.OnSurface,
    inverseOnSurface = AppColors.Background,
    error = AppColors.Error,
    onError = AppColors.OnError,
    errorContainer = AppColors.ErrorContainer,
    onErrorContainer = AppColors.OnErrorContainer,
    outline = AppColors.Outline,
    outlineVariant = AppColors.OutlineVariant,
    scrim = Color.Black,
)

/**
 * Цвета для glow-эффектов, не вписывающиеся в M3 ColorScheme.
 */
data class AppExtraColors(
    val glowAccent: Color = Color(0x66E94560),
    val glowAccentLg: Color = Color(0x4DE94560),
    val accentHover: Color = AppColors.AccentPrimaryHover,
    val accentPressed: Color = AppColors.AccentPrimaryPressed,
    val statusSuccess: Color = AppColors.StatusSuccess,
    val statusWarning: Color = AppColors.StatusWarning,
    val statusError: Color = AppColors.StatusError,
    val textSecondary: Color = AppColors.TextSecondary,
    val borderSubtle: Color = AppColors.BorderSubtle,
    val surfaceBright: Color = AppColors.SurfaceBright,
    val surfaceMuted: Color = AppColors.SurfaceMuted,
    val surfaceContainerLowest: Color = AppColors.SurfaceContainerLowest,
)

val LocalAppExtraColors = staticCompositionLocalOf { AppExtraColors() }

/**
 * Корневая тема Interior AI. Применяется ко всему приложению.
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = appColorScheme,
        typography = appTypography(),
        shapes = appShapes,
    ) {
        CompositionLocalProvider(LocalAppExtraColors provides AppExtraColors()) {
            content()
        }
    }
}
