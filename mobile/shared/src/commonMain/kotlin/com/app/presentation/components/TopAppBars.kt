package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppDimensions
import com.app.presentation.theme.AppRadius

/**
 * Главный AppBar: Logo + «Interior AI» + SmartBadge.
 * Полупрозрачный фон с blur (приближённо через полупрозрачный цвет).
 */
@Composable
fun MainTopAppBar(
    credits: Int,
    onCreditsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(AppDimensions.topBarHeight)
            .background(AppColors.Background.copy(alpha = 0.7f))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))),
                contentAlignment = Alignment.Center,
            ) {
                Text("AI", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Text("Interior AI", color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
        }
        SmartBadge(credits = credits, onClick = onCreditsClick)
    }
}

/**
 * Nested AppBar с кнопкой «Назад».
 */
@Composable
fun NestedTopAppBar(
    title: String,
    onBack: () -> Unit,
    credits: Int,
    onCreditsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(AppDimensions.topBarHeight)
            .background(AppColors.Background.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                tint = AppColors.OnSurface,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(title, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        SmartBadge(credits = credits, onClick = onCreditsClick)
    }
}