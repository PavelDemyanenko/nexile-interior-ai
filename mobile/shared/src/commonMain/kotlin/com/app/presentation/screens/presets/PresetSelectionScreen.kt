package com.app.presentation.screens.presets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.domain.models.Preset
import com.app.presentation.components.EmptyState
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.MainTopAppBar
import com.app.presentation.components.SkeletonCard
import com.app.presentation.components.StyleCard
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.PresetSelectionViewModel
import com.app.presentation.viewmodels.CATEGORY_LABELS
import org.koin.compose.viewmodel.koinViewModel

private val PRESET_IMAGES = mapOf(
    "scandi" to "https://lh3.googleusercontent.com/aida-public/AB6AXuCipUlX-rV0g0jWr3hS99p6600-MKIHmFR13k-N30oDXCYMH_raqvDRHxyxGNWwTo4ZTnpsEaP14UHtr5rSKhDxpRaK-55Dyd7sCmjTjK-ZwQfG2gDnzRnEOdKkf_M9rVYqKohCmgi9CBEBhPjJZkKIwknGZrQgem12disAgMFupLRtK89r065AsBhXPugQ6WNDSUxHQXLh0vqDj2oCXS6Mb8mt37SpAOx_D625hlm4cMv0Yp6qzhun",
    "minimalism" to "https://lh3.googleusercontent.com/aida-public/AB6AXuDU0pgN66prMQPcWeY66vp_G3FWk6PQwbwYEQk0K2xFc5SLJ_lgVLTUWHCKWxbOwq5zrN7JUhwZNDrbs-5sHR8UcktDtVDmF32gtAT9hxcsibuGxO3PhZ1aDT5z11C7hI9F_H75IFXWGAqEvHzF9ZPNXXimST217OlSHU2ACu0sWR7Slc14mr-GdXH8Q1yxWpuO7lSW8SnEFgxP5Oeb08ripZiV5ETxdp5GENcoDMVXmvpLu_XlHsvV",
    "loft" to "https://lh3.googleusercontent.com/aida-public/AB6AXuB3VNI9BrQyqPLFrIOHofpYzQgWtqRnE8qhwYU4GYA5IX4zEGL11BeBdTYi7_ozdOTKfx3ZjX6GISv6bTEfLvMhOjXk36u98OKI8ny4F5gtlGWyDkvLf5bwHijshu6MfLKZ9dmZtmvD_WTHpV4zCUVcrTQ883lKYh6sTP4ZTw9ZO6p_OlP39IkrcX-TkOrerKwagJ0QDQlTZPla3C4HWDLyaZB-DpsuxWSGYCzJPe9fUe-1oZMK7fnX",
    "classic" to "https://lh3.googleusercontent.com/aida-public/AB6AXuAECRJJ_dlP9kwlAVfgIMbxIa1d12sAyZ3mgz6op5tqOQEAtRGL6E0kTCo_FOc6atJS9T4sNXTxwGFc0f5Snlk3OrvTfYWN87DpzBTd2ZwXLkghI9WMVhq_Kz301Qzd0T5o-1JTxDE4fnBrT2VkuMRzCS7p1F-8AQZVp8W8tSp4TqkRlBI1FHyas4WlymUP7jYinoQRGE-CdJgUpxUBhCgqNVAe0_wboMceCkN53Oosl9wJHPvWde_p",
    "japandi" to "https://lh3.googleusercontent.com/aida-public/AB6AXuAL9B6D-296_mpt-i_dw9fQog8hWYmoGGAgOAcXtkecm9GAaxCbfMO31Cng4_6fU4d2peoiTc-fkvJM3WaPo2I9kFOqe92Dw9pABq46msPNz0dQ6h_Xj2-op_FAYzalQo0nlblPY7c3EgwNUCYZRggFc3pMiZj1Zvk02GoeL8wpc1yRLKHt4hRXNslb21Yq2pEM_njG6c4Ks9bbA4DrIc8hZ8wMns1W-bdtXQ9RhCTHTzOFNElE58nV",
    "modern" to "https://lh3.googleusercontent.com/aida-public/AB6AXuCcPEwWKDbLuIJjx5FIzjzAZHV812sBQvaEK-DG1nFbUtbteTA-HWSgFS8YMdrQMBGMNUpKhJCyQu9B1h_b_63MnacWxhBxJlDQqsJdWCCqFRZv80zOyd-Ktewkvmr61dVXAqB-whS4PMO2dbxpVU3SCSLg2qmvaRhf1Iv3heWFWAQ7V9eKIrqXax-UZmrK7B_7PC3iW5n-bBz3yLVTM6ui5KwcFz9meX72pqMN7ZVy4squQ-2Zw1HY",
)

private val STATIC_FILTERS = listOf(
    "all" to "Все",
    "popular" to "Популярные",
    "premium" to "Премиум",
)

@Composable
fun PresetSelectionScreen(
    onPresetSelected: (String) -> Unit,
    onPresetDetails: (String) -> Unit,
    onCreditsClick: () -> Unit,
) {
    val viewModel: PresetSelectionViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadPresets() }

    val isSelected = state.selectedSlug != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MainTopAppBar(credits = state.credits, onCreditsClick = onCreditsClick)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Какой интерьер\nвам близок?",
                    color = Color.White,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-0.5).sp,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.full))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(AppRadius.full))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        BasicTextField(
                            value = state.query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 15.sp,
                            ),
                            cursorBrush = SolidColor(AppColors.AccentPrimary),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (state.query.isEmpty()) {
                                    Text(
                                        text = "Опишите словами...",
                                        color = AppColors.TextSecondary,
                                        fontSize = 15.sp,
                                    )
                                }
                                innerTextField()
                            },
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(STATIC_FILTERS + state.categories.map { it to (CATEGORY_LABELS[it] ?: it) }) { (key, label) ->
                        val selected = state.filter == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(
                                    if (selected) Color.White else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    1.dp,
                                    if (selected) Color.White else Color.White.copy(alpha = 0.1f),
                                    RoundedCornerShape(AppRadius.full),
                                )
                                .clickable { viewModel.onFilterChange(key) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.Black else AppColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            when (val list = state.presets) {
                is ListState.Loading -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(6) { SkeletonCard(modifier = Modifier.fillMaxWidth().aspectRatio(0.8f)) }
                }
                is ListState.Empty -> EmptyState(
                    icon = Icons.Filled.SearchOff,
                    title = "Стиль не найден",
                    description = "Попробуйте другое описание",
                    modifier = Modifier.fillMaxSize(),
                )
                is ListState.Error -> ErrorState(
                    message = list.message,
                    onRetry = { viewModel.loadPresets() },
                    modifier = Modifier.fillMaxSize(),
                )
                is ListState.Loaded -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list.items, key = { it.slug }) { preset ->
                        val imageUrl = resolvePresetImage(preset)
                        val subtitle = resolveSubtitle(preset)
                        val isPremium = preset.premium || preset.slug.contains("loft", ignoreCase = true)

                        StyleCard(
                            name = preset.name,
                            style = preset.style,
                            imageUrl = imageUrl,
                            selected = state.selectedSlug == preset.slug,
                            premium = isPremium,
                            subtitle = subtitle,
                            onClick = {
                                viewModel.selectPreset(preset.slug)
                                onPresetDetails(preset.slug)
                            },
                        )
                    }
                }
            }
        }

        val buttonAlpha by animateFloatAsState(if (isSelected) 1f else 0.5f, label = "btnAlpha")

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xFF141313).copy(alpha = 0.95f))
                .border(1.dp, AppColors.BorderSubtle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = {
                        state.selectedSlug?.let { slug -> onPresetSelected(slug) }
                    },
                    enabled = isSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .alpha(buttonAlpha),
                    shape = RoundedCornerShape(AppRadius.full),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                    ),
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
                        Text(
                            text = "Выбрать стиль",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (!isSelected) {
                    Text(
                        text = "Выберите стиль, чтобы продолжить",
                        color = AppColors.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

private fun resolvePresetImage(preset: Preset): String {
    preset.imageUrl?.let { return it }
    val key = when {
        preset.slug.contains("scand", ignoreCase = true) || preset.name.contains("Сканди", ignoreCase = true) -> "scandi"
        preset.slug.contains("minimal", ignoreCase = true) || preset.name.contains("Минимализм", ignoreCase = true) -> "minimalism"
        preset.slug.contains("loft", ignoreCase = true) || preset.name.contains("Лофт", ignoreCase = true) -> "loft"
        preset.slug.contains("classic", ignoreCase = true) || preset.name.contains("Классика", ignoreCase = true) -> "classic"
        preset.slug.contains("japan", ignoreCase = true) || preset.name.contains("Джапанди", ignoreCase = true) -> "japandi"
        preset.slug.contains("modern", ignoreCase = true) || preset.name.contains("Модерн", ignoreCase = true) -> "modern"
        else -> "scandi"
    }
    return PRESET_IMAGES[key] ?: PRESET_IMAGES.values.first()
}

private fun resolveSubtitle(preset: Preset): String {
    return when {
        preset.slug.contains("scand", ignoreCase = true) || preset.name.contains("Сканди", ignoreCase = true) -> "Выбор 80%, уют и свет"
        preset.slug.contains("minimal", ignoreCase = true) || preset.name.contains("Минимализм", ignoreCase = true) -> "Чистые линии"
        preset.slug.contains("loft", ignoreCase = true) || preset.name.contains("Лофт", ignoreCase = true) -> "Индустриальный шарм"
        preset.slug.contains("classic", ignoreCase = true) || preset.name.contains("Классика", ignoreCase = true) -> "Элегантность и традиции"
        preset.slug.contains("japan", ignoreCase = true) || preset.name.contains("Джапанди", ignoreCase = true) -> "Баланс и покой"
        preset.slug.contains("modern", ignoreCase = true) || preset.name.contains("Модерн", ignoreCase = true) -> "Современный комфорт"
        else -> preset.description ?: preset.style
    }
}
