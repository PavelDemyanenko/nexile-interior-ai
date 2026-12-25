package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppDimensions
import com.app.presentation.theme.AppRadius

enum class TabItem(val route: String, val label: String, val icon: ImageVector) {
    HOME("com.app.HomeDest", "Главная", Icons.Filled.Home),
    STUDIO("com.app.PresetSelectionDest", "Студия", Icons.Filled.AutoAwesome),
    GALLERY("com.app.GalleryDest", "Галерея", Icons.Filled.GridView),
    PROFILE("com.app.ProfileDest", "Профиль", Icons.Filled.Person),
}

@Composable
fun BottomTabBar(
    currentRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    hasUnreadNotifications: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(AppDimensions.bottomBarHeight)
            .background(AppColors.Surface.copy(alpha = 0.95f))
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabItem.entries.forEach { item ->
            val active = currentRoute.startsWith(item.route)
            TabButton(
                item = item,
                active = active,
                onClick = { onSelect(item.route) },
                showBadge = item == TabItem.PROFILE && hasUnreadNotifications,
            )
        }
    }
}

@Composable
private fun TabButton(item: TabItem, active: Boolean, onClick: () -> Unit, showBadge: Boolean = false) {
    val contentColor = if (active) Color.White else AppColors.TextSecondary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(AppRadius.full))
            .then(
                if (active) Modifier.background(AppColors.SurfaceContainerHigh)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp),
                )
                if (showBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AppColors.AccentPrimary)
                            .border(1.dp, AppColors.Surface, CircleShape)
                    )
                }
            }
            Text(
                text = item.label,
                color = contentColor,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 10.sp,
            )
        }
    }
}
