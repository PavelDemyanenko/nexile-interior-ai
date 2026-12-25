package com.app.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Адаптивная вёрстка: определение размера окна для tablet/phone.
 * Based on Material 3 window size classes (simplified).
 */
enum class WindowSizeClass {
    COMPACT,   // < 600 dp — phone portrait
    MEDIUM,    // 600–840 dp — phone landscape / small tablet
    EXPANDED,  // > 840 dp — tablet / desktop
}

@Composable
fun rememberWindowSizeClass(width: Dp): WindowSizeClass = remember(width) {
    when {
        width < 600.dp -> WindowSizeClass.COMPACT
        width < 840.dp -> WindowSizeClass.MEDIUM
        else -> WindowSizeClass.EXPANDED
    }
}

/**
 * Рекомендованное количество колонок сетки для размера окна.
 */
fun WindowSizeClass.gridColumns(): Int = when (this) {
    WindowSizeClass.COMPACT -> 2
    WindowSizeClass.MEDIUM -> 3
    WindowSizeClass.EXPANDED -> 4
}

/**
 * Рекомендованная максимальная ширина контента для center-alignment на больших экранах.
 */
fun WindowSizeClass.contentMaxWidth(): Dp = when (this) {
    WindowSizeClass.COMPACT -> Dp.Infinity
    WindowSizeClass.MEDIUM -> 600.dp
    WindowSizeClass.EXPANDED -> 840.dp
}
