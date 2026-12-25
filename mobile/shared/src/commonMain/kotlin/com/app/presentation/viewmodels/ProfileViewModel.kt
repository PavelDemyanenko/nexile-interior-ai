package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.network.uiMessage
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.NotificationRepository
import com.app.presentation.components.UiState
import com.app.data.models.UsageStatsResponse
import com.app.data.models.UserProfileResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Экран профиля пользователя.
 */
class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
    private val notificationRepository: NotificationRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<UserProfileResponse>>(UiState.Loading)
    val state = _state.asStateFlow()

    val credits = billingRepository.balance
    val unreadCount = notificationRepository.unreadCount

    private val _usage = MutableStateFlow<UsageStatsResponse?>(null)
    val usage = _usage.asStateFlow()

    /** Гость: учётной записи в БД нет (`/users/me` отвечает 404), профиля нет - показываем приглашение зарегистрироваться. */
    val isGuest: Boolean get() = authRepository.isGuest

    init { load() }

    fun load() {
        if (isGuest) {
            _state.value = UiState.Idle
            return
        }
        viewModelScope.launch {
            _state.value = UiState.Loading
            viewModelScope.launch { runCatching { billingRepository.getCreditBalance() } }
            viewModelScope.launch { runCatching { notificationRepository.getUnreadCount() } }
            viewModelScope.launch { runCatching { billingRepository.getUsageStats() }.onSuccess { _usage.value = it } }
            try {
                _state.value = UiState.Content(authRepository.getProfile())
            } catch (e: Throwable) {
                _state.value = UiState.Error(e.uiMessage())
            }
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            onDone()
        }
    }

    private val _logoutAllError = MutableStateFlow<String?>(null)

    /** Сообщение, если «Выйти со всех устройств» не удалось (сессия при этом сохраняется - можно повторить). */
    val logoutAllError = _logoutAllError.asStateFlow()

    fun logoutAll(onDone: () -> Unit) {
        viewModelScope.launch {
            _logoutAllError.value = null
            try {
                authRepository.logoutAll()
                onDone()
            } catch (e: Throwable) {
                _logoutAllError.value = "Не удалось выйти на всех устройствах: ${e.uiMessage()}. Вы остаётесь в аккаунте — попробуйте ещё раз."
            }
        }
    }

    private val _deleteAccountError = MutableStateFlow<String?>(null)

    /** Сообщение, если удаление аккаунта не удалось (аккаунт при этом остаётся активным - можно повторить). */
    val deleteAccountError = _deleteAccountError.asStateFlow()

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            _deleteAccountError.value = null
            try {
                authRepository.deleteAccount()
                onDone()
            } catch (e: Throwable) {
                _deleteAccountError.value = "Не удалось удалить аккаунт: ${e.uiMessage()}. Попробуйте ещё раз."
            }
        }
    }
}