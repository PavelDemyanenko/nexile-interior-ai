package com.app.presentation.purchase

/**
 * No payment provider is bundled in the open-source build, so on-device purchases are unavailable.
 * The backend still exposes the provider-agnostic confirm endpoint; a real store integration plugs
 * in here (see the desktop/ios factories for the no-op shape to mirror).
 */
actual fun createPurchaseService(): PurchaseService = AndroidPurchaseService()

private class AndroidPurchaseService : PurchaseService {
    override suspend fun isPurchaseAvailable(): Boolean = false

    override suspend fun purchase(productId: String, appUserId: String?): PurchaseResult =
        PurchaseResult.Failure("Платёжный провайдер не настроен в этой сборке")
}
