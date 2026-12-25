package com.app.presentation.purchase

/** Safe no-op stub - Оплата в магазине is Android-only. */
actual fun createPurchaseService(): PurchaseService = DesktopPurchaseService()

private class DesktopPurchaseService : PurchaseService {
    override suspend fun isPurchaseAvailable(): Boolean = false
    override suspend fun purchase(productId: String, appUserId: String?): PurchaseResult = PurchaseResult.Failure("not supported")
}
