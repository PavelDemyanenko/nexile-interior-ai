package com.app.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.data.models.NotificationResponse
import com.app.data.network.uiMessage
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.NotificationRepository
import com.app.presentation.components.ListState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Экран уведомлений.
 */
class NotificationsViewModel(
    private val notificationRepository: NotificationRepository,
    private val billingRepository: BillingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<ListState<NotificationResponse>>(ListState.Loading)
    val state = _state.asStateFlow()

    /** Общий кэшированный баланс — тот же источник, что использует Home/Result/Gallery. */
    val credits = billingRepository.balance

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = ListState.Loading
            launch { try { billingRepository.getCreditBalance() } catch (_: Throwable) {} }
            launch { try { notificationRepository.getUnreadCount() } catch (_: Throwable) {} }
            try {
                val items = notificationRepository.getNotifications()
                _state.value = if (items.isEmpty()) ListState.Empty else ListState.Loaded(items)
            } catch (e: Throwable) {
                _state.value = ListState.Error(e.uiMessage())
            }
        }
    }

    fun markRead(notificationId: String) {
        val current = _state.value
        if (current is ListState.Loaded) {
            _state.value = ListState.Loaded(current.items.map {
                if (it.notificationId == notificationId) it.copy(isRead = true) else it
            })
        }
        viewModelScope.launch {
            try { notificationRepository.markRead(notificationId) }
            catch (_: Throwable) {}
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            try { notificationRepository.markAllRead(); load() }
            catch (e: Throwable) { _state.value = ListState.Error(e.uiMessage()) }
        }
    }
}