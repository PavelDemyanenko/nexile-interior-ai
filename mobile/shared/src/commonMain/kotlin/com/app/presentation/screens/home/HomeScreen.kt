package com.app.presentation.screens.home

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ImageSearch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.domain.models.Design
import com.app.domain.models.Preset
import com.app.presentation.components.EmptyState
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.MainTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.SkeletonCard
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.theme.AppTypeSizes
import com.app.presentation.viewmodels.HomeViewModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.todayIn
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onNewDesign: () -> Unit,
    onDesignClick: (String) -> Unit,
    onGallery: () -> Unit,
    onCreditsClick: () -> Unit,
    onPresetClick: (String) -> Unit,
) {
    val viewModel: HomeViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
    ) {
        MainTopAppBar(credits = state.credits, onCreditsClick = onCreditsClick)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Hero: Split Before/After CTA Banner
            item {
                HeroNewDesignBanner(onClick = onNewDesign)
            }

            // Section: Recent Designs
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Мои последние дизайны",
                            color = AppColors.Primary,
                            fontSize = AppTypeSizes.headlineLgMobile,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.sm))
                                .clickable(onClick = onGallery)
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = "Все",
                                color = AppColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    when (val recent = state.recentDesigns) {
                        is ListState.Loading -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(3) {
                                    item { SkeletonCard(modifier = Modifier.size(180.dp, 160.dp)) }
                                }
                            }
                        }
                        is ListState.Empty -> {
                            EmptyState(
                                icon = Icons.Filled.Add,
                                title = "Здесь появятся ваши дизайны",
                                description = "Начните с первого проекта",
                            ) {
                                PrimaryButton(text = "Создать первый дизайн", onClick = onNewDesign)
                            }
                        }
                        is ListState.Error -> {
                            ErrorState(
                                message = recent.message,
                                onRetry = { viewModel.load() },
                                modifier = Modifier.height(160.dp),
                            )
                        }
                        is ListState.Loaded -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(recent.items, key = { it.id }) { design ->
                                    RecentDesignCard(
                                        design = design,
                                        onClick = { onDesignClick(design.taskId) },
                                    )
                                }
                                item {
                                    ExploreMoreCard(onClick = onGallery)
                                }
                            }
                        }
                    }
                }
            }

            // Section: Popular Styles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Популярные стили",
                        color = AppColors.Primary,
                        fontSize = AppTypeSizes.headlineLgMobile,
                        fontWeight = FontWeight.Bold,
                    )

                    when (val presets = state.popularPresets) {
                        is ListState.Loading -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(3) {
                                    item { SkeletonCard(modifier = Modifier.size(160.dp, 180.dp)) }
                                }
                            }
                        }
                        is ListState.Empty -> {
                            Text("Стили не найдены", color = AppColors.TextSecondary)
                        }
                        is ListState.Error -> {
                            ErrorState(
                                message = presets.message,
                                onRetry = { viewModel.load() },
                                modifier = Modifier.height(160.dp),
                            )
                        }
                        is ListState.Loaded -> {
                            val items = presets.items
                            val maxUsage = items.maxOfOrNull { it.usageCount } ?: 0
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (row in items.chunked(2)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        for (preset in row) {
                                            PopularStyleGridCard(
                                                preset = preset,
                                                maxUsageCount = maxUsage,
                                                onClick = { onPresetClick(preset.slug) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (row.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroNewDesignBanner(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(28.dp))
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = "https://lh3.googleusercontent.com/aida-public/AB6AXuDGKHktlAA5W1gFl0hr3b5g0gWcE9RqdxTTJzDUfqtEyYPO5-7DO_AnpztZn7AnH6bBGQlRb4uNI9bPE9PJVXsf2VaZLF261OjsAKx3RpkbyJHSBOobBzWaY2OMG1oLQGtWXFZtW7Lc0CjqIao4TjD8JKEsOlLSVOH1AC0PkjKWEEKn-DtMaMe2xalaqQJLXo6EcUhjTS4h4A-Gr3RbFtFTtZEwAyGJgx9ZUAaCTLEjLEFp8JSTlEmg",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxSize()
                    .background(AppColors.BorderSubtle)
            )
            AsyncImage(
                model = "https://lh3.googleusercontent.com/aida-public/AB6AXuCuGwi3KQvSMTY0hR9YFtsNRx7f4yW89xRo9d4gQ4fUFkP0jVupK5CE87tSph30uBumPTS1RPNxkeuvTC6vlTLOw_x9D7M1N1n-ooyab2C8e0FBerk1BX5gk-arz3hx9cjve_YypONvNpDGSRpTayXwbGcwLWPZWpckd3h7f-wWvvB33OJtKkxrpjoLPGvjn0wMdZkV7IuiqntCEwcJrLzzOjPcdV-pKcFKffiChTWkdzbbUBWwVBlO",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.85f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0A0A0A).copy(alpha = 0.75f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                .padding(vertical = 20.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Новый дизайн",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Создайте интерьер мечты за секунды",
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RecentDesignCard(design: Design, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(200.dp)
            .height(170.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.SurfaceMuted)
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        if (design.imagePath.isNotBlank()) {
            AsyncImage(
                model = design.imagePath,
                contentDescription = design.style,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.92f)),
                        startY = 50f,
                    )
                )
        )

        // Top Style Badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = design.style ?: "Дизайн",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Bottom Info
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        ) {
            Text(
                // Prefer the preset the user actually picked (e.g. "Софт Лофт") over the AI's own
                // free-text style, which is inconsistent and often generic - not set for
                // custom-prompt-only generations, hence the fallback. roomType deliberately not
                // used here - it's even less reliable ("Универсальный" whenever the model can't tell).
                text = design.presetName ?: design.style ?: "Дизайн",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatFriendlyDate(design.createdAt),
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun ExploreMoreCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(160.dp)
            .height(170.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.SurfaceMuted)
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ImageSearch,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Посмотреть все\nгенерации",
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun PopularStyleGridCard(
    preset: Preset,
    maxUsageCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val popularityPercent = if (maxUsageCount > 0) (preset.usageCount * 100 / maxUsageCount) else 0
    val showBadge = popularityPercent >= 50

    val presetImage = preset.imageUrl ?: when {
        preset.slug.contains("scand", ignoreCase = true) || preset.name.contains("Сканди", ignoreCase = true) -> "https://lh3.googleusercontent.com/aida-public/AB6AXuCipUlX-rV0g0jWr3hS99p6600-MKIHmFR13k-N30oDXCYMH_raqvDRHxyxGNWwTo4ZTnpsEaP14UHtr5rSKhDxpRaK-55Dyd7sCmjTjK-ZwQfG2gDnzRnEOdKkf_M9rVYqKohCmgi9CBEBhPjJZkKIwknGZrQgem12disAgMFupLRtK89r065AsBhXPugQ6WNDSUxHQXLh0vqDj2oCXS6Mb8mt37SpAOx_D625hlm4cMv0Yp6qzhun"
        preset.slug.contains("loft", ignoreCase = true) || preset.name.contains("Лофт", ignoreCase = true) -> "https://lh3.googleusercontent.com/aida-public/AB6AXuB3VNI9BrQyqPLFrIOHofpYzQgWtqRnE8qhwYU4GYA5IX4zEGL11BeBdTYi7_ozdOTKfx3ZjX6GISv6bTEfLvMhOjXk36u98OKI8ny4F5gtlGWyDkvLf5bwHijshu6MfLKZ9dmZtmvD_WTHpV4zCUVcrTQ883lKYh6sTP4ZTw9ZO6p_OlP39IkrcX-TkOrerKwagJ0QDQlTZPla3C4HWDLyaZB-DpsuxWSGYCzJPe9fUe-1oZMK7fnX"
        preset.slug.contains("minimal", ignoreCase = true) || preset.name.contains("Минимализм", ignoreCase = true) -> "https://lh3.googleusercontent.com/aida-public/AB6AXuDU0pgN66prMQPcWeY66vp_G3FWk6PQwbwYEQk0K2xFc5SLJ_lgVLTUWHCKWxbOwq5zrN7JUhwZNDrbs-5sHR8UcktDtVDmF32gtAT9hxcsibuGxO3PhZ1aDT5z11C7hI9F_H75IFXWGAqEvHzF9ZPNXXimST217OlSHU2ACu0sWR7Slc14mr-GdXH8Q1yxWpuO7lSW8SnEFgxP5Oeb08ripZiV5ETxdp5GENcoDMVXmvpLu_XlHsvV"
        else -> "https://lh3.googleusercontent.com/aida-public/AB6AXuAECRJJ_dlP9kwlAVfgIMbxIa1d12sAyZ3mgz6op5tqOQEAtRGL6E0kTCo_FOc6atJS9T4sNXTxwGFc0f5Snlk3OrvTfYWN87DpzBTd2ZwXLkghI9WMVhq_Kz301Qzd0T5o-1JTxDE4fnBrT2VkuMRzCS7p1F-8AQZVp8W8tSp4TqkRlBI1FHyas4WlymUP7jYinoQRGE-CdJgUpxUBhCgqNVAe0_wboMceCkN53Oosl9wJHPvWde_p"
    }

    Box(
        modifier = modifier
            .height(160.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.SurfaceMuted)
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = presetImage,
            contentDescription = preset.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.95f)),
                        startY = 40f,
                    )
                )
        )

        if (showBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "Выбор $popularityPercent%",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Text(
            text = preset.name,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        )
    }
}

private fun formatFriendlyDate(dateStr: String?): String {
    if (dateStr.isNullOrBlank()) return "Недавно"
    val isoDate = dateStr.substringBefore("T").substringBefore(" ")
    val parsed = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate
    val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
    val diff = parsed.daysUntil(today)
    return when {
        diff <= 0 -> "Сегодня"
        diff == 1 -> "Вчера"
        diff in 2..6 -> "$diff дня назад"
        diff in 7..13 -> "Неделю назад"
        diff in 14..29 -> "${diff / 7} нед. назад"
        diff in 30..364 -> "${diff / 30} мес. назад"
        diff >= 365 -> "${diff / 365} г. назад"
        else -> isoDate
    }
}
