package com.app.presentation.screens.notifications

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.data.models.NotificationResponse
import com.app.data.models.toFileUrl
import com.app.presentation.components.EmptyState
import com.app.presentation.components.ErrorState
import com.app.presentation.components.ListState
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.SkeletonCard
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.NotificationsViewModel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.todayIn
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onCreditsClick: () -> Unit = {},
    onDesignClick: (String) -> Unit = {},
    onOfferClick: () -> Unit = {},
) {
    val viewModel: NotificationsViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    var selectedFilter by remember { mutableStateOf("Все") }
    val filters = listOf("Все", "Дизайны", "Акции")

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        // Оставляем title пустым, так как крупный заголовок будет в скроллящемся контенте
        NestedTopAppBar(title = "", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)

        when (val s = state) {
            is ListState.Loading -> {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkeletonCard(modifier = Modifier.fillMaxWidth().height(40.dp))
                    repeat(4) { SkeletonCard(modifier = Modifier.fillMaxWidth().height(140.dp)) }
                }
            }
            is ListState.Empty -> {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(8.dp))
                    HeaderAndFilters(selectedFilter, { selectedFilter = it }, filters)
                    EmptyState(
                        icon = Icons.Filled.NotificationsOff,
                        title = "Нет уведомлений",
                        description = "Здесь будут появляться обновления статуса дизайнов и специальные предложения.",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            is ListState.Error -> {
                ErrorState(
                    message = s.message,
                    onRetry = { viewModel.load() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            is ListState.Loaded -> {
                val notifications = s.items
                val filteredList = when (selectedFilter) {
                    "Дизайны" -> notifications.filter { it.type?.contains("DESIGN", ignoreCase = true) == true }
                    "Акции" -> notifications.filter { it.type?.contains("OFFER", ignoreCase = true) == true || it.type?.contains("PROMO", ignoreCase = true) == true }
                    else -> notifications
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        HeaderAndFilters(selectedFilter, { selectedFilter = it }, filters)
                    }

                    items(filteredList, key = { it.notificationId }) { notification ->
                        NotificationCard(
                            notification = notification,
                            onClick = {
                                if (!notification.isRead) viewModel.markRead(notification.notificationId)
                                val taskId = notification.taskId
                                if (notification.type?.contains("DESIGN", ignoreCase = true) == true && taskId != null) {
                                    onDesignClick(taskId)
                                } else if (notification.type?.contains("OFFER", ignoreCase = true) == true) {
                                    onOfferClick()
                                }
                            }
                        )
                    }

                    if (filteredList.isEmpty()) {
                        item {
                            Text(
                                text = "Нет уведомлений в этой категории",
                                color = AppColors.TextSecondary,
                                modifier = Modifier.padding(top = 32.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderAndFilters(
    selectedFilter: String,
    onFilterSelect: (String) -> Unit,
    filters: List<String>
) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = "Уведомления",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Последние действия и обновления для ваших проектов.",
            color = AppColors.TextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(24.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(filters) { filter ->
                val isSelected = selectedFilter == filter
                Text(
                    text = filter,
                    color = if (isSelected) Color.White else AppColors.TextSecondary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.clickable { onFilterSelect(filter) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun NotificationCard(
    notification: NotificationResponse,
    onClick: () -> Unit
) {
    val isUnread = !notification.isRead
    val uiConfig = resolveNotificationUiConfig(notification.type)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Иконка / Изображение
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF2A2A2A))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                // Иконка всегда снизу — служит фоллбэком для битых/пустых ссылок
                Icon(
                    imageVector = uiConfig.icon,
                    contentDescription = null,
                    tint = uiConfig.tint,
                    modifier = Modifier.size(24.dp)
                )

                if (!notification.imagePath.isNullOrBlank()) {
                    AsyncImage(
                        model = notification.imagePath.toFileUrl(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Непрочитанный статус (Glow Dot)
                if (isUnread) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 4.dp, start = 4.dp)
                    ) {
                        // Эффект свечения
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(AppColors.AccentPrimary.copy(alpha = 0.3f))
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .align(Alignment.Center)
                                .clip(CircleShape)
                                .background(AppColors.AccentPrimary)
                        )
                    }
                }
            }

            Spacer(Modifier.width(16.dp))

            // Текстовый контент
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Бейдж
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = uiConfig.badgeText,
                            color = AppColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    // Время
                    Text(
                        text = formatNotificationTime(notification.createdAt),
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = notification.title ?: "Уведомление",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp
                )

                Spacer(Modifier.height(4.dp))

                notification.message?.let {
                    Text(
                        text = it,
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

// Конфигуратор UI-элементов в зависимости от типа уведомления
private data class NotificationUiConfig(
    val badgeText: String,
    val icon: ImageVector,
    val tint: Color
)

private fun resolveNotificationUiConfig(type: String?): NotificationUiConfig {
    return when {
        type?.contains("DESIGN", ignoreCase = true) == true ->
            NotificationUiConfig("ДИЗАЙН", Icons.Filled.AutoAwesome, Color.White)
        type?.contains("OFFER", ignoreCase = true) == true || type?.contains("PROMO", ignoreCase = true) == true ->
            NotificationUiConfig("АКЦИЯ", Icons.Filled.LocalOffer, AppColors.AccentSecondary)
        type?.contains("TRANSACTION", ignoreCase = true) == true || type?.contains("BILLING", ignoreCase = true) == true ->
            NotificationUiConfig("БИЛЛИНГ", Icons.Filled.AccountBalanceWallet, AppColors.StatusSuccess)
        type?.contains("SYSTEM", ignoreCase = true) == true ->
            NotificationUiConfig("СИСТЕМА", Icons.Filled.Settings, AppColors.TextSecondary)
        else ->
            NotificationUiConfig("ОБНОВЛЕНИЕ", Icons.Filled.NotificationsOff, AppColors.TextSecondary)
    }
}

// Утилита для форматирования времени (например: "2 ч. назад", "Вчера", "24 Окт")
private fun formatNotificationTime(dateStr: String?): String {
    if (dateStr.isNullOrBlank()) return "Недавно"
    return try {
        // Ожидается формат ISO, например "2026-10-24T14:30:00Z"
        val isoDate = dateStr.substringBefore("T")
        val parsed = LocalDate.parse(isoDate)
        val today = kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault())
        val diff = parsed.daysUntil(today)

        when {
            diff == 0 -> "Сегодня" // Для точности часов нужен парсинг Instant, оставляем "Сегодня" для упрощения
            diff == 1 -> "Вчера"
            diff in 2..365 -> "${parsed.dayOfMonth} ${monthName(parsed.monthNumber)}"
            else -> isoDate
        }
    } catch (e: Exception) {
        "Недавно"
    }
}

private fun monthName(month: Int): String {
    return listOf("Янв", "Фев", "Мар", "Апр", "Мая", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек").getOrElse(month - 1) { "" }
}
