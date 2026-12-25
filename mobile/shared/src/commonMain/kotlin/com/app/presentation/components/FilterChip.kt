package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

/**
 * Чип-фильтр (FilterChip) в стиле Deep Tech Noir.
 * Selected = акцентный фон, unselected = surface.
 * [locked] — показывает иконку замка (фича недоступна на текущем тарифе).
 */
@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.full))
            .background(if (selected) AppColors.AccentPrimary else AppColors.SurfaceContainer)
            .border(1.dp, if (selected) AppColors.AccentPrimary else AppColors.BorderSubtle, RoundedCornerShape(AppRadius.full))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = if (selected) AppColors.Primary else AppColors.OnSurfaceVariant,
            )
            if (locked) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Недоступно на вашем тарифе",
                    tint = if (selected) AppColors.Primary else AppColors.TextSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
