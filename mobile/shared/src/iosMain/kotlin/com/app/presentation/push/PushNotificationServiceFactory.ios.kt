package com.app.presentation.push

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Safe no-op stub - провайдер Push (the app's push provider, see [createPushNotificationService]'s
 * Android actual) is Android-only, so real iOS push would need a separate raw-APNs integration -
 * a future round, once an Apple Developer Program membership exists (the app isn't published
 * anywhere yet and the Xcode project's TEAM_ID is currently empty). This exists only so the
 * expect/actual compiles for the iOS targets; requestPermission() always returns false, so the UI
 * never claims push is actually available on this platform.
 */
actual fun createPushNotificationService(): PushNotificationService = IosPushNotificationService()

private class IosPushNotificationService : PushNotificationService {
    override val platform: String = "IOS"

    override fun initialize() {}
    override suspend fun getToken(): String? = null
    override suspend fun requestPermission(): Boolean = false
    override val incomingPush: Flow<PushPayload> = MutableSharedFlow()
}
