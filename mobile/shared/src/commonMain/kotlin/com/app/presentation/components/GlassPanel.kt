package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

/**
 * GlassPanel — полупрозрачная поверхность с размытием (Deep Tech Noir).
 * В Compose без недавних RenderEffect используем полупрозрачный фон-контейнер + border.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(AppRadius.xl),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppColors.SurfaceContainer.copy(alpha = 0.8f))
            .padding(0.dp),
    ) {
        content()
    }
}