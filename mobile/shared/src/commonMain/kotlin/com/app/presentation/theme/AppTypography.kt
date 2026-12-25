package com.app.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp

private val emNegative = TextUnit(-0.02f, TextUnitType.Em)
private val emPositive = TextUnit(0.05f, TextUnitType.Em)

/**
 * Типографическая система Interior AI.
 * Соответствует токенам из design/shared/design-tokens.js.
 * Использует SansSerif (≈Geist) и Monospace (≈JetBrains Mono).
 */
fun appTypography(): Typography {
    val sans = FontFamily.SansSerif
    val mono = FontFamily.Monospace
    return Typography(
        headlineLarge = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.headlineXl, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold, letterSpacing = emNegative),
        headlineMedium = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.headlineLg, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = emNegative),
        titleLarge = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.headlineLgMobile, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.headlineSm, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.bodyMd, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
        bodyMedium = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.bodySm, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
        bodySmall = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.bodyXs, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
        labelMedium = TextStyle(fontFamily = mono, fontSize = AppTypeSizes.labelXs, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = emPositive),
        labelSmall = TextStyle(fontFamily = sans, fontSize = AppTypeSizes.bodySm, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Дополнительные текстовые стили для технических лейблов (JetBrains Mono).
 */
object AppTextStyles {
    val labelXsMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = AppTypeSizes.labelXs,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = emPositive,
    )
    val codeMd = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = AppTypeSizes.codeMd,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    )
}
