package com.app.presentation.push

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** No delivery channel exists for desktop Compose - push was not requested for this platform. */
actual fun createPushNotificationService(): PushNotificationService = DesktopPushNotificationService()

private class DesktopPushNotificationService : PushNotificationService {
    override val platform: String = "DESKTOP"

    override fun initialize() {}
    override suspend fun getToken(): String? = null
    override suspend fun requestPermission(): Boolean = true
    override val incomingPush: Flow<PushPayload> = MutableSharedFlow()
}
