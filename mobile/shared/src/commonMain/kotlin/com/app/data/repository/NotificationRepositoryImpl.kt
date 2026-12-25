package com.app.data.repository

import com.app.data.network.ApiService
import com.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Реализация [NotificationRepository]. */
class NotificationRepositoryImpl(private val api: ApiService) : NotificationRepository {
    private val _unreadCount = MutableStateFlow<Long?>(null)
    override val unreadCount = _unreadCount.asStateFlow()

    override suspend fun getNotifications(page: Int, size: Int) = api.getNotifications(page, size).content

    override suspend fun getUnreadCount(): Long {
        val count = api.getUnreadCount().count
        _unreadCount.value = count
        return count
    }

    override suspend fun markRead(notificationId: String) {
        api.markNotificationRead(notificationId)
        _unreadCount.value = ((_unreadCount.value ?: 1L) - 1).coerceAtLeast(0)
    }

    override suspend fun markAllRead() {
        api.markAllNotificationsRead()
        _unreadCount.value = 0
    }
}
