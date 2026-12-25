package com.app.presentation.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

/**
 * Skeleton-блок с shimmer-анимацией для состояния загрузки.
 * Стандартизированный паттерн «3 skeleton cards» из UX spec.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppRadius.lg,
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Restart),
        label = "shimmerX",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            AppColors.SurfaceContainerLow,
            AppColors.SurfaceContainerHigh,
            AppColors.SurfaceContainerLow,
        ),
        start = Offset(translateAnim * -300f, 0f),
        end = Offset(translateAnim * 300f, 0f),
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush),
    )
}

/** Стандартная карточка-скелетон. */
@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    ShimmerBox(modifier = modifier, cornerRadius = AppRadius.xl)
}

/** Кольцевой индикатор загрузки в фирменном акцентном цвете. */
@Composable
fun LoadingIndicator(modifier: Modifier = Modifier) {
    androidx.compose.material3.CircularProgressIndicator(
        modifier = modifier,
        color = AppColors.AccentPrimary,
    )
}