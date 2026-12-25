package com.app.presentation.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Размерные токены дизайн-системы Deep Tech Noir.
 * Источник: design/shared/design-tokens.js + UX spec §1 spacing scale.
 */
object AppDimensions {
    // Spacing scale
    val stackXs = 4.dp
    val stackSm = 8.dp
    val stackMd = 16.dp
    val stackLg = 24.dp
    val stackXl = 32.dp
    val stack2xl = 48.dp
    val marginSm = 16.dp
    val marginMd = 32.dp
    val gutter = 24.dp

    // Icon sizes
    val iconXs = 16.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
    val iconLg = 32.dp
    val iconXl = 48.dp

    // Component heights
    val topBarHeight = 64.dp
    val bottomBarHeight = 64.dp
    val buttonHeightMd = 44.dp
    val buttonHeightLg = 56.dp
    val touchTarget = 44.dp
}

/**
 * Типографика дизайн-системы Deep Tech Noir.
 * Семейства: Geist (UI) и JetBrains Mono (технические лейблы).
 * В Compose Multiplatform без кастомных шрифтов используем системные семейства
 * SansSerif (≈Geist) и Monospace (≈JetBrains Mono) с выверенными размерами/весами.
 */
object AppTypeSizes {
    val headlineXl = 40.sp
    val headlineLg = 32.sp
    val headlineLgMobile = 24.sp
    val headlineSm = 20.sp
    val bodyMd = 16.sp
    val bodySm = 14.sp
    val bodyXs = 12.sp
    val buttonMd = 14.sp
    val labelXs = 12.sp
    val codeMd = 14.sp
}
