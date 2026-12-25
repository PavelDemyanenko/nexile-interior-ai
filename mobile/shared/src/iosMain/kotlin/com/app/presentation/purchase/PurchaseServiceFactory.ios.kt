package com.app.presentation.purchase

/**
 * Safe no-op stub - Оплата в магазине is Android-only (провайдер has no iOS presence), so real iOS
 * purchases would need a separate StoreKit integration - a future round, once an Apple Developer
 * Program membership exists (same precedent as [com.app.presentation.push.PushNotificationService]'s
 * iOS stub).
 */
actual fun createPurchaseService(): PurchaseService = IosPurchaseService()

private class IosPurchaseService : PurchaseService {
    override suspend fun isPurchaseAvailable(): Boolean = false
    override suspend fun purchase(productId: String, appUserId: String?): PurchaseResult = PurchaseResult.Failure("not supported")
}
