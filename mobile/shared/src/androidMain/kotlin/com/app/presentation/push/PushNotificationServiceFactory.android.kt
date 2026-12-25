package com.app.presentation.push

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * No push transport is bundled in the open-source build; delivery is disabled server-side
 * (LoggingPushService). A real transport (FCM, a store push SDK, …) plugs in here.
 */
actual fun createPushNotificationService(): PushNotificationService = AndroidPushNotificationService()

private class AndroidPushNotificationService : PushNotificationService {
    override val platform: String = "ANDROID"

    override fun initialize() {}

    override suspend fun getToken(): String? = null

    override suspend fun requestPermission(): Boolean = true

    override val incomingPush: Flow<PushPayload> = MutableSharedFlow()
}
