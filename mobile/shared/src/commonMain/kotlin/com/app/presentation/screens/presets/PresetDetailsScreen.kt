package com.app.presentation.screens.presets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.domain.models.Preset
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.PresetDetailsViewModel
import org.koin.compose.viewmodel.koinViewModel

private val DEFAULT_HERO = "https://lh3.googleusercontent.com/aida-public/AB6AXuAECRJJ_dlP9kwlAVfgIMbxIa1d12sAyZ3mgz6op5tqOQEAtRGL6E0kTCo_FOc6atJS9T4sNXTxwGFc0f5Snlk3OrvTfYWN87DpzBTd2ZwXLkghI9WMVhq_Kz301Qzd0T5o-1JTxDE4fnBrT2VkuMRzCS7p1F-8AQZVp8W8tSp4TqkRlBI1FHyas4WlymUP7jYinoQRGE-CdJgUpxUBhCgqNVAe0_wboMceCkN53Oosl9wJHPvWde_p"

private val DEFAULT_GALLERY = listOf(
    "https://lh3.googleusercontent.com/aida-public/AB6AXuAExRfpgQ4RDwqiZxjUF681gcIQtpiVdCSLrOz7qaRV1-aKAvpS0-32djxSQ9k9V_WLAYkqSlGnRrHwmXy-IcRPpwXvKi5rrp4ToPmyFxX1er1MAyo6XAv0WNpdC-O1WeE8-1aoYqJiQhdTTZjw4Y8VkdlgSl8gAW0xccD4PcMx8Ey3EbZuPC9HX-R0t-O3q9a8BEHOnhheQJsgJQxe8ClRgjVG83IEN3jpbvWE0fUJ7vlUvAetcSdF",
    "https://lh3.googleusercontent.com/aida-public/AB6AXuDppQKY76u4aRxaufeFxD8sPbOA2KEDpznQwzfDVMUlUJu4nR2xTrsqFpxocGdKXj-uKQJczZh3aTfrXrrMIYggbMv_3_g8hI9JVCnqQIWNnDwxF_teSbk4iewpi6VGoLyGp6JeWohfPHdMQUbk_VxWlX37gC-xPRrtnj_OJbqTceFAbnADWQ0KkgHsA6eI_hp3p-TrZI1cLCMRKfwVInYSOssYFV911zUmgu56q1yV31_ynImKvlO-",
    "https://lh3.googleusercontent.com/aida-public/AB6AXuBbpIZTEZjtKNtJC8fC651D7Q27Y4pPA7VVhcna5UcaKFOLdNkKGf6AocUD2UeWa8_eHR-UsSijHuldSO9akEEt4Vp7oEraaOfmKRviSjEjpFTl2EURFfCewQsOEz6z5Y9Acp0DkHH9jcW3OJaxVeTGb9hfmzxJy4I6U_3f1KbvrZFSg8mPKV_pdB7HhodEcskgPTLfsEk3SNMx2sf3IUre1KY1xHM_LmUUuqUZcDozk5WSIhFdrbHi",
)

@Composable
fun PresetDetailsScreen(
    slug: String,
    onUseStyle: () -> Unit,
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
    onSeeAllGallery: () -> Unit = {},
) {
    val viewModel: PresetDetailsViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(slug) { viewModel.load(slug) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NestedTopAppBar(
                title = state.presetName ?: "Стиль интерьера",
                onBack = onBack,
                credits = state.credits,
                onCreditsClick = onCreditsClick,
            )

            when (val s = state.uiState) {
                is UiState.Idle,
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(s.message, color = AppColors.StatusError, modifier = Modifier.padding(16.dp))
                    }
                }
                is UiState.Content -> {
                    val preset = s.data
                    PresetDetailsContent(
                        preset = preset,
                        onUseStyle = onUseStyle,
                        onSeeAllGallery = onSeeAllGallery,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xFF141313).copy(alpha = 0.95f))
                .border(1.dp, AppColors.BorderSubtle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Button(
                onClick = onUseStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(AppRadius.full),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(0.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.linearGradient(
                                listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                            ),
                            shape = RoundedCornerShape(AppRadius.full),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Выбрать стиль",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetDetailsContent(
    preset: Preset,
    onUseStyle: () -> Unit,
    onSeeAllGallery: () -> Unit,
) {
    val heroImage = preset.imageUrl ?: DEFAULT_HERO
    val galleryImages = preset.galleryImages.ifEmpty { DEFAULT_GALLERY }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero Section
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                AsyncImage(
                    model = heroImage,
                    contentDescription = preset.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFF141313).copy(alpha = 0.5f),
                                    Color(0xFF141313),
                                ),
                                startY = 100f,
                            )
                        )
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF141313).copy(alpha = 0.75f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
                        .padding(16.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(AppColors.SurfaceContainerHighest)
                                .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(AppRadius.full))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.AccentPrimary)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = (preset.mood ?: preset.roomType ?: "Эстетика").uppercase(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                            )
                        }

                        if (preset.premium) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.full))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "ПРЕМИУМ · ×1,5 КРЕДИТА",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = preset.name,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = preset.description ?: "Сбалансированный дизайн интерьера с продуманным подбором освещения и мебели.",
                            color = AppColors.OnSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }

        // Philosophy Card
        item {
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF201F1F).copy(alpha = 0.5f))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Философия",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = null,
                            tint = AppColors.Outline,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = preset.philosophy ?: preset.description ?: "Исследование гармонии пространства, геометрии и функциональных акцентов. Форма подчиняется комфорту и уюту.",
                        color = AppColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
        }

        // Color Palette & Materials
        item {
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF201F1F).copy(alpha = 0.5f))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Цветовая палитра и материалы",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    val palette = if (preset.colorPalette.isNotEmpty()) {
                        preset.colorPalette
                    } else {
                        listOf("#1A1A24", "#E94560", "#2A2A35", "#E5E2E1")
                    }

                    palette.forEach { colorEntry ->
                        val hexPart = colorEntry.substringBefore("—").trim()
                        val namePart = colorEntry.substringAfter("—", "").trim()
                        val parsedColor = parseHexColor(hexPart)
                        val colorName = namePart.ifBlank { hexPart.uppercase() }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(parsedColor)
                                    .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = colorName,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp,
                                )
                                Text(
                                    text = hexPart.uppercase(),
                                    color = AppColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Defining Elements
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "КЛЮЧЕВЫЕ ЭЛЕМЕНТЫ",
                    color = AppColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp,
                )

                val keyElements = preset.keyElements.ifEmpty {
                    listOf("Теневой UI", "Тех-акценты", "Стекло", "Контраст")
                }
                val keyIcons = listOf(
                    Icons.Filled.DarkMode,
                    Icons.Filled.Memory,
                    Icons.Filled.BlurOn,
                    Icons.Filled.Contrast,
                )
                keyElements.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, label ->
                            FeatureIconCard(
                                icon = keyIcons[(rowIdx * 2 + colIdx) % keyIcons.size],
                                label = label,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Inspiration Gallery
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Галерея вдохновения",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Смотреть все",
                        color = AppColors.AccentPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onSeeAllGallery),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(20.dp))
                ) {
                    AsyncImage(
                        model = galleryImages.getOrElse(0) { DEFAULT_GALLERY[0] },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        AsyncImage(
                            model = galleryImages.getOrElse(1) { DEFAULT_GALLERY[1] },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        AsyncImage(
                            model = galleryImages.getOrElse(2) { DEFAULT_GALLERY[2] },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureIconCard(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF201F1F).copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppColors.SurfaceContainerHighest)
                    .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label.uppercase(),
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
            )
        }
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        val cleanHex = hex.removePrefix("#").trim()
        val colorInt = when (cleanHex.length) {
            6 -> "FF$cleanHex".toLong(16)
            8 -> cleanHex.toLong(16)
            3 -> "FF${cleanHex.map { "$it$it" }.joinToString("")}".toLong(16)
            else -> 0xFF2A2A2A
        }
        Color(colorInt)
    } catch (_: Exception) {
        AppColors.SurfaceContainerHigh
    }
}
