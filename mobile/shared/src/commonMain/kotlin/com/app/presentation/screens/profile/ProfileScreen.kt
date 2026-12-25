package com.app.presentation.screens.profile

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NoAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.ConfirmationDialog
import com.app.presentation.components.ErrorState
import com.app.presentation.components.GuestAuthPrompt
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.MainTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.ProfileViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Экран профиля в стиле Deep Tech Noir.
 */
@Composable
fun ProfileScreen(
    onLogout: () -> Unit,
    onSubscriptions: () -> Unit,
    onNotifications: () -> Unit,
    onGallery: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
    onHowto: () -> Unit,
    onCreditsClick: () -> Unit,
    onEditProfile: () -> Unit = {},
    onRegister: () -> Unit = {},
    onSignIn: () -> Unit = {},
) {
    val viewModel: ProfileViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadCount.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.load() }

    if (showDeleteAccountDialog) {
        ConfirmationDialog(
            title = "Удалить аккаунт?",
            message = "Вы выйдете из аккаунта на всех устройствах. Данные и загруженные фото будут " +
                "удалены в течение 30 дней. Это действие нельзя отменить.",
            confirmText = "Удалить",
            dismissText = "Отмена",
            onConfirm = {
                showDeleteAccountDialog = false
                viewModel.deleteAccount(onLogout)
            },
            onDismiss = { showDeleteAccountDialog = false },
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        MainTopAppBar(credits = credits ?: 0, onCreditsClick = onCreditsClick)

        if (viewModel.isGuest) {
            GuestProfilePrompt(
                onSignIn = onSignIn,
                onRegister = onRegister,
                onAbout = onAbout,
                onHelp = onHelp,
            )
            return@Column
        }

        when (val s = state) {
            is UiState.Idle,
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            is UiState.Error -> {
                ErrorState(
                    message = s.message,
                    onRetry = { viewModel.load() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            is UiState.Content -> {
                val user = s.data
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .padding(bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {

                    // 1. Карточка пользователя
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF1C1B1B))
                            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
                            .padding(20.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Аватарка (градиент с первой буквой имени)
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = user.username.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(Modifier.width(16.dp))

                            Column {
                                Text(
                                    text = user.username,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = user.email,
                                    color = AppColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    // 2. Баланс и тариф — паритет с карточкой "Баланс кредитов" на web-профиле
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF1C1B1B))
                            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "БАЛАНС КРЕДИТОВ",
                                    color = AppColors.TextSecondary,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.sp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "${credits ?: 0} CR",
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Тариф " + planLabel(usage?.plan),
                                    color = AppColors.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    // 3. Основное меню (Контент и биллинг)
                    MenuGroup {
                        MenuRow(icon = Icons.Filled.Edit, label = "Редактировать профиль", onClick = onEditProfile)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(icon = Icons.Filled.PhotoLibrary, label = "Мои дизайны", onClick = onGallery)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(icon = Icons.Filled.WorkspacePremium, label = "Тариф и кредиты", onClick = onSubscriptions)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        val hasUnread = (unreadCount ?: 0) > 0
                        MenuRow(
                            icon = Icons.Filled.Notifications,
                            label = "Уведомления",
                            onClick = onNotifications,
                            iconTint = if (hasUnread) AppColors.AccentPrimary else Color.White,
                            showBadge = hasUnread,
                        )
                    }

                    // 4. Меню приложения (Инфо и помощь)
                    MenuGroup {
                        MenuRow(icon = Icons.AutoMirrored.Filled.HelpOutline, label = "Помощь", onClick = onHelp)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(icon = Icons.Filled.School, label = "Как пользоваться", onClick = onHowto)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(icon = Icons.Filled.Info, label = "О сервисе", onClick = onAbout)
                    }

                    // 5. Опасная зона
                    MenuGroup {
                        MenuRow(
                            icon = Icons.AutoMirrored.Filled.Logout,
                            label = "Выйти из аккаунта",
                            onClick = { viewModel.logout(onLogout) },
                            iconTint = AppColors.StatusError,
                            textColor = AppColors.StatusError,
                            showArrow = false
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(
                            icon = Icons.Filled.NoAccounts,
                            label = "Выйти со всех устройств",
                            onClick = { viewModel.logoutAll(onLogout) },
                            iconTint = AppColors.StatusError,
                            textColor = AppColors.StatusError,
                            showArrow = false
                        )
                        val logoutAllError by viewModel.logoutAllError.collectAsStateWithLifecycle()
                        logoutAllError?.let { message ->
                            Text(
                                message,
                                color = AppColors.StatusError,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(horizontal = 16.dp))
                        MenuRow(
                            icon = Icons.Filled.DeleteForever,
                            label = "Удалить аккаунт",
                            onClick = { showDeleteAccountDialog = true },
                            iconTint = AppColors.StatusError,
                            textColor = AppColors.StatusError,
                            showArrow = false
                        )
                        val deleteAccountError by viewModel.deleteAccountError.collectAsStateWithLifecycle()
                        deleteAccountError?.let { message ->
                            Text(
                                message,
                                color = AppColors.StatusError,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun planLabel(plan: String?): String = when (plan?.uppercase()) {
    "START" -> "Старт"
    "PROFI" -> "Профи"
    "STUDIO" -> "Студия"
    else -> "Без подписки"
}

@Composable
private fun MenuGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1B1B))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
    ) {
        content()
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    iconTint: Color = Color.White,
    textColor: Color = Color.White,
    showArrow: Boolean = true,
    showBadge: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                if (showBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AppColors.AccentPrimary)
                            .border(1.dp, Color(0xFF1C1B1B), CircleShape)
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = label,
                color = textColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (showArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Перейти",
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Профиль гостя: вместо данных аккаунта - приглашение войти/зарегистрироваться и справочные разделы. */
@Composable
private fun GuestProfilePrompt(
    onSignIn: () -> Unit,
    onRegister: () -> Unit,
    onAbout: () -> Unit,
    onHelp: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GuestAuthPrompt(
            text = "Гость может смотреть стили и цены. Войдите или зарегистрируйтесь, чтобы создавать " +
                "дизайны, сохранять их в галерее и получить первую генерацию бесплатно.",
            onSignIn = onSignIn,
            onRegister = onRegister,
        )
        Text(
            "Помощь",
            color = Color.White,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onHelp).padding(vertical = 12.dp),
        )
        Text(
            "О сервисе и документы",
            color = Color.White,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onAbout).padding(vertical = 12.dp),
        )
    }
}
