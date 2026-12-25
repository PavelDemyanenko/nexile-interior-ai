package com.app.presentation.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.ErrorState
import com.app.presentation.components.GlassTextInput
import com.app.presentation.components.LoadingIndicator
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.components.PrimaryButton
import com.app.presentation.components.SettingToggleRow
import com.app.presentation.components.UiState
import com.app.presentation.push.PushNotificationService
import com.app.presentation.theme.AppColors
import com.app.presentation.viewmodels.ProfileEditViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Экран редактирования профиля (Deep Tech Noir).
 */
@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val viewModel: ProfileEditViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credits by viewModel.credits.collectAsStateWithLifecycle()
    val pushNotificationService: PushNotificationService = koinInject()
    // Push is only real on Android this round (see PushNotificationServiceFactory.ios.kt) - iOS's
    // requestPermission() always returns false, so showing a toggle that can never actually turn
    // on would be misleading rather than just informative.
    val showPushToggle = pushNotificationService.platform == "ANDROID"

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Редактировать профиль", onBack = onBack, credits = credits ?: 0, onCreditsClick = {})

        when (val s = state) {
            is UiState.Idle,
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            is UiState.Error -> {
                ErrorState(message = s.message, onRetry = { viewModel.load() }, modifier = Modifier.fillMaxSize())
            }
            is UiState.Content -> {
                val form = s.data
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    GlassTextInput(
                        label = "EMAIL",
                        value = form.email,
                        onValueChange = {},
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextInput(
                        label = "ИМЯ ПОЛЬЗОВАТЕЛЯ",
                        value = form.username,
                        onValueChange = { value -> viewModel.updateForm { it.copy(username = value) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextInput(
                        label = "ИМЯ",
                        value = form.firstName,
                        onValueChange = { value -> viewModel.updateForm { it.copy(firstName = value) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextInput(
                        label = "ФАМИЛИЯ",
                        value = form.lastName,
                        onValueChange = { value -> viewModel.updateForm { it.copy(lastName = value) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextInput(
                        label = "ТЕЛЕФОН",
                        value = form.phoneNumber,
                        onValueChange = { value -> viewModel.updateForm { it.copy(phoneNumber = value) } },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SettingToggleRow(
                        title = "Email о готовых дизайнах",
                        subtitle = "Письмо с результатом и товарами при завершении генерации",
                        checked = form.emailNotificationsEnabled,
                        onCheckedChange = viewModel::setEmailNotificationsEnabled,
                    )

                    SettingToggleRow(
                        title = "Новости и акции",
                        subtitle = "Скидки, акции и новости сервиса",
                        checked = form.marketingEmailsEnabled,
                        onCheckedChange = viewModel::setMarketingEmailsEnabled,
                    )

                    if (showPushToggle) {
                        SettingToggleRow(
                            title = "Push-уведомления",
                            subtitle = "О готовности дизайна",
                            checked = form.pushNotificationsEnabled,
                            onCheckedChange = viewModel::setPushNotificationsEnabled,
                        )
                    }

                    if (form.saveError != null) {
                        Text(form.saveError, color = AppColors.StatusError)
                    }

                    PrimaryButton(
                        text = "Сохранить",
                        onClick = { viewModel.save(onSaved) },
                        loading = form.isSaving,
                        enabled = form.username.isNotBlank(),
                        fullMax = true,
                    )
                }
            }
        }
    }
}
