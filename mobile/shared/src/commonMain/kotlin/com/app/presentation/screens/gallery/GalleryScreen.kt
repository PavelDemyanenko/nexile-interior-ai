package com.app.presentation.screens.gallery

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.domain.models.Design
import com.app.presentation.components.EmptyState
import com.app.presentation.components.GuestAuthPrompt
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.MainTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.SkeletonCard
import com.app.presentation.components.rememberImageSharer
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.viewmodels.CATEGORY_LABELS
import com.app.presentation.viewmodels.GalleryViewModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.todayIn
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun GalleryScreen(
    onDesignClick: (String) -> Unit,
    onNewDesign: () -> Unit,
    onCreditsClick: () -> Unit,
    onSignIn: () -> Unit = {},
    onRegister: () -> Unit = {},
) {
    val viewModel: GalleryViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    var selectedCategory by remember { mutableStateOf("all") }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        MainTopAppBar(credits = credits ?: 0, onCreditsClick = onCreditsClick)

        if (viewModel.isGuest) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                GuestAuthPrompt(
                    text = "Здесь будут ваши дизайны. Войдите или зарегистрируйтесь, чтобы создавать " +
                        "интерьеры и сохранять их в галерее.",
                    onSignIn = onSignIn,
                    onRegister = onRegister,
                )
            }
            return@Column
        }

        when (val s = state) {
            is ListState.Loading -> {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkeletonCard(modifier = Modifier.fillMaxWidth().height(40.dp))
                    SkeletonCard(modifier = Modifier.fillMaxWidth().height(220.dp))
                    SkeletonCard(modifier = Modifier.fillMaxWidth().height(220.dp))
                }
            }
            is ListState.Empty -> EmptyState(
                icon = Icons.Filled.Add,
                title = "У вас пока нет дизайнов",
                description = "Создайте первый дизайн за 5 секунд",
                modifier = Modifier.fillMaxSize(),
                action = { PrimaryButton(text = "Создать первый", onClick = onNewDesign) },
            )
            is ListState.Error -> ErrorState(
                message = s.message,
                onRetry = { viewModel.load() },
                modifier = Modifier.fillMaxSize()
            )
            is ListState.Loaded -> {
                val designs = s.items

                // 1. Подсчет количества дизайнов для каждой категории (по categoryGroup пресета, а не по тексту style)
                val categoryCounts = CATEGORY_LABELS.keys.associateWith { group ->
                    designs.count { it.categoryGroup == group }
                }

                // 2. Сортировка фильтров: сначала те, где есть дизайны (по убыванию), потом остальные
                val sortedCategories = CATEGORY_LABELS.keys.sortedByDescending { categoryCounts[it] ?: 0 }
                val dynamicFilters = listOf("all") + sortedCategories

                val filteredDesigns = if (selectedCategory == "all") {
                    designs
                } else {
                    designs.filter { it.categoryGroup == selectedCategory }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Text(
                            text = "Мои дизайны",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(dynamicFilters) { filterKey ->
                                val isSelected = selectedCategory == filterKey
                                val label = if (filterKey == "all") "Все" else CATEGORY_LABELS[filterKey] ?: filterKey
                                val count = if (filterKey == "all") designs.size else categoryCounts[filterKey] ?: 0

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AppRadius.full))
                                        .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.06f))
                                        .border(
                                            1.dp,
                                            if (isSelected) Color.White else Color.White.copy(alpha = 0.1f),
                                            RoundedCornerShape(AppRadius.full)
                                        )
                                        .clickable { selectedCategory = filterKey }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color.Black else AppColors.TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )

                                        // 3. Бейдж количества
                                        if (count > 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .height(20.dp)
                                                    .widthIn(min = 20.dp)
                                                    .clip(RoundedCornerShape(AppRadius.full))
                                                    .background(if (isSelected) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f))
                                                    .padding(horizontal = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (count > 99) "99+" else count.toString(),
                                                    color = if (isSelected) Color.Black else Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(filteredDesigns, key = { it.id }) { design ->
                        GalleryItemCard(
                            design = design,
                            onClick = { onDesignClick(design.taskId) }
                        )
                    }

                    item {
                        NewDesignCard(onClick = onNewDesign)
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryItemCard(design: Design, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.SurfaceContainerLow)
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = design.imagePath.takeIf { it.isNotBlank() } ?: "https://example.com/placeholder.jpg",
            contentDescription = design.style,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xFF141313).copy(alpha = 0.8f)),
                        startY = 100f
                    )
                )
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(AppRadius.full))
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = design.style ?: "Дизайн",
                color = Color.Black,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        var menuExpanded by remember { mutableStateOf(false) }
        val imageSharer = rememberImageSharer(onResult = {})

        Box(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Опции",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = AppColors.SurfaceContainer,
            ) {
                DropdownMenuItem(
                    text = { Text("Поделиться", color = Color.White) },
                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White) },
                    onClick = {
                        menuExpanded = false
                        imageSharer.share(
                            design.imagePath,
                            "Мой новый интерьер в стиле «${design.presetName ?: design.style ?: "Interior AI"}», созданный в Interior AI",
                        )
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF201F1F).copy(alpha = 0.6f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column {
                Text(
                    // Prefer the preset the user actually picked (e.g. "Софт Лофт") over the AI's
                    // own free-text style - not set for custom-prompt-only generations, hence the
                    // fallback. roomType deliberately not used here - it's even less reliable
                    // ("Универсальный" whenever the model can't tell).
                    text = design.presetName ?: design.style ?: "Комната",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatFriendlyDate(design.createdAt),
                    color = AppColors.TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}

@Composable
private fun NewDesignCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Новый дизайн",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Создайте интерьер мечты за секунды",
                color = AppColors.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                letterSpacing = 0.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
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
