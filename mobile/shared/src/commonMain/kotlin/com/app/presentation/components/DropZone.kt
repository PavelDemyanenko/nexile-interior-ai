package com.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius

sealed interface DropZoneState {
    data object Empty : DropZoneState
    data class Loaded(val imagePath: String, val contentType: String? = null) : DropZoneState
    data object Analyzing : DropZoneState
    data class Analyzed(val roomType: String, val imagePath: String) : DropZoneState
    data class Error(val message: String) : DropZoneState
}

@Composable
fun DropZone(
    state: DropZoneState,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit = onPickImage,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.x2xl)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.02f))
            .then(
                if (state is DropZoneState.Empty) {
                    Modifier.dashedBorder(Color.White.copy(alpha = 0.15f), shape, 1.5.dp, 8.dp, 8.dp)
                } else {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.1f), shape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            is DropZoneState.Empty -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "Загрузите фото комнаты",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Выберите фото из галереи или\nсделайте новый снимок.",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DropZoneGhostButton(
                            text = "Снять фото",
                            icon = Icons.Filled.CameraAlt,
                            onClick = onTakePhoto,
                            modifier = Modifier.weight(1f)
                        )
                        DropZoneGhostButton(
                            text = "Из галереи",
                            icon = Icons.Filled.Image,
                            onClick = onPickImage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            is DropZoneState.Loaded, is DropZoneState.Analyzed -> {
                val imagePath = when (state) {
                    is DropZoneState.Loaded -> state.imagePath
                    is DropZoneState.Analyzed -> state.imagePath
                    else -> ""
                }

                Box(modifier = Modifier.fillMaxSize().background(AppColors.SurfaceContainerLow)) {
                    AsyncImage(
                        model = imagePath.takeIf { it.isNotBlank() } ?: "https://example.com/room.jpg",
                        contentDescription = "Выбранное фото",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF141313).copy(alpha = 0.7f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Обновить фото",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                val showBadge = state is DropZoneState.Analyzed
                val roomText = if (state is DropZoneState.Analyzed) state.roomType else ""

                if (showBadge) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(Color(0xFF141313).copy(alpha = 0.8f))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(AppRadius.full))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = AppColors.StatusSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = roomText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            is DropZoneState.Analyzing -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AppColors.AccentPrimary, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Анализ пространства...", color = AppColors.OnSurface, fontWeight = FontWeight.Medium)
                }
            }

            is DropZoneState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, AppColors.StatusError.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            tint = AppColors.StatusError,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    val displayError = when {
                        state.message.contains("Internal server error", ignoreCase = true) -> "Ошибка сервера"
                        state.message.contains("timeout", ignoreCase = true) -> "Превышено время ожидания"
                        state.message.isBlank() -> "Неизвестная ошибка"
                        else -> state.message
                    }

                    Text(
                        text = displayError,
                        color = AppColors.StatusError,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Не удалось загрузить фото.\nПопробуйте выбрать другой снимок.",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DropZoneGhostButton(
                            text = "Снять фото",
                            icon = Icons.Filled.CameraAlt,
                            onClick = onTakePhoto,
                            modifier = Modifier.weight(1f)
                        )
                        DropZoneGhostButton(
                            text = "Из галереи",
                            icon = Icons.Filled.Image,
                            onClick = onPickImage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DropZoneGhostButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                color = AppColors.OnSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
