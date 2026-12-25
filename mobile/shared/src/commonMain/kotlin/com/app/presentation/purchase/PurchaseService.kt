package com.app.presentation.purchase

/**
 * Платформенный доступ к покупкам (Android - Оплата в магазине, iOS/Desktop - недоступно, см. actual
 * фабрики). Тот же expect/actual паттерн, что уже используется у `PushNotificationService`, чтобы
 * платформенные конструкторные зависимости (Context на Android) не протекали в сигнатуру, видимую
 * commonMain/Koin.
 *
 * Сервер никогда не доверяет клиенту сумме/плану - только `invoiceId` из [PurchaseResult.Success],
 * который бэкенд сам проверяет через магазин приложений API (см. `ApiService.confirmPurchase`).
 */
interface PurchaseService {
    /** Доступна ли покупка вообще (регион/аккаунт) - проверить перед показом кнопки "купить". */
    suspend fun isPurchaseAvailable(): Boolean

    /** Запускает покупку одного продукта (consumable-пакет кредитов или подписка) по его store productId. [appUserId] - id пользователя нашего сервиса: провайдер запоминает его в инвойсе, и без него бэкенд не может привязать оплату к аккаунту. */
    suspend fun purchase(productId: String, appUserId: String? = null): PurchaseResult

    /**
     * Актуальные цены из провайдер (productId -> готовая подпись, напр. "990 ₽"). Пустая карта, если
     * SDK недоступен - экраны тогда показывают захардкоженные цены-фолбэк.
     */
    suspend fun getProductPrices(productIds: List<String>): Map<String, String> = emptyMap()
}

sealed class PurchaseResult {
    data class Success(val invoiceId: String) : PurchaseResult()
    data object Cancelled : PurchaseResult()
    data class Failure(val message: String) : PurchaseResult()
}

/** Фабрика, скрывающая платформенные конструкторные зависимости (Context на Android) от Koin DI. */
expect fun createPurchaseService(): PurchaseService
