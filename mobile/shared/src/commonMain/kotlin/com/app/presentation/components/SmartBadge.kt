package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppDimensions
import com.app.presentation.theme.AppRadius
import com.app.presentation.theme.AppTypeSizes

/**
 * SmartBadge — бейдж баланса кредитов (CR) в AppBar.
 * Кликабельный → переход на экран тарифов.
 */
@Composable
fun SmartBadge(
    credits: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.full))
            .background(AppColors.SurfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Bolt,
            contentDescription = null,
            tint = AppColors.AccentPrimary,
            modifier = Modifier.size(AppDimensions.iconSm),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = formatCredits(credits),
            color = AppColors.OnSurface,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = AppTypeSizes.labelXs,
        )
    }
}

/** Форматирование: 1288 → "1,288 CR". */
fun formatCredits(value: Int): String {
    val str = value.toString()
    val formatted = buildString {
        for (i in str.indices) {
            if (i > 0 && (str.length - i) % 3 == 0) append(' ')
            append(str[i])
        }
    }
    return "$formatted CR"
}