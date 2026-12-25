package com.app.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppDimensions
import com.app.presentation.theme.AppRadius
import com.app.presentation.theme.LocalAppExtraColors

/**
 * Основная кнопка (Primary CTA) с акцентным градиентом и glow-эффектом.
 * States: default, hover(opacity-90), pressed(scale-95), disabled(opacity-50), loading(spinner).
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    fullMax: Boolean = false,
) {
    val scale by animateFloatAsState(if (enabled) 1f else 0.95f, tween(200), label = "btnScale")
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (fullMax) Modifier.fillMaxWidth() else Modifier)
            .height(AppDimensions.buttonHeightLg)
            .scale(scale),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(AppRadius.lg),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.linearGradient(
                        listOf(AppColors.AccentPrimary, AppColors.AccentSecondary),
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                ),
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = AppColors.Primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(text, color = AppColors.Primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Вторичная кнопка с поверхностью-контейнером.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fullMax: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .then(if (fullMax) Modifier.fillMaxWidth() else Modifier)
            .height(AppDimensions.buttonHeightLg),
        enabled = enabled,
        shape = RoundedCornerShape(AppRadius.lg),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AppColors.SurfaceContainer,
            contentColor = AppColors.OnSurface,
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.BorderSubtle),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = AppColors.OnSurface, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Ghost-кнопка (прозрачный текст).
 */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = LocalAppExtraColors.current.accentHover, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = LocalAppExtraColors.current.accentHover, fontWeight = FontWeight.SemiBold)
    }
}