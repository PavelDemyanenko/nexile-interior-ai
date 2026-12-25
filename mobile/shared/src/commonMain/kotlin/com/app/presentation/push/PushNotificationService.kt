package com.app.presentation.push

import kotlinx.coroutines.flow.Flow

/**
 * Платформенный доступ к push-уведомлениям (Android — провайдер Push, iOS — пока заглушка, см.
 * actual фабрики). Плоский интерфейс + `expect fun createPushNotificationService()` - по тому же
 * паттерну, что уже есть у `ImageCompressor`/`SecureStorage`, чтобы платформенные конструкторные
 * зависимости (Context на Android) не протекали в сигнатуру, видимую commonMain/Koin.
 */
interface PushNotificationService {
    /** "ANDROID" | "IOS" | "DESKTOP" - matches backend's device_token.platform column. */
    val platform: String

    /** Инициализация платформенного SDK (на Android - no-op, `провайдерPushClient.init` вызывается в `DesignGenApp`). */
    fun initialize()

    /** Текущий токен устройства для отправки push, либо null если недоступен/не получен. */
    suspend fun getToken(): String?

    /**
     * Запрашивает у ОС разрешение на показ уведомлений. Возвращает true, если разрешение уже
     * выдано или было выдано только что; false, если пользователь отказал (в т.ч. если отказ был
     * ранее и система больше не показывает системный диалог повторно).
     */
    suspend fun requestPermission(): Boolean

    /** Входящие push, полученные пока приложение было на переднем плане. */
    val incomingPush: Flow<PushPayload>
}

/**
 * Типы push-уведомлений от бэкенда.
 */
enum class PushType {
    GENERATION_COMPLETED,
    GENERATION_FAILED,
    ORDER_STATUS_CHANGED,
    CREDITS_UPDATED,
    GENERIC,
}

/**
 * Структура push-уведомления.
 */
data class PushPayload(
    val type: PushType,
    val taskId: String? = null,
    val orderId: String? = null,
    val title: String,
    val body: String,
)

/**
 * Парсинг payload из push-уведомления. Бэкенд (`NotificationManager.sendPushNotification`)
 * кладёт классификацию события в `data["type"]` ("DESIGN_COMPLETED"/"DESIGN_FAILED") и taskId в
 * `data["taskId"]` - заголовок/текст приходят отдельно через магазин приложений `notification`-блок и должны
 * быть влиты в `data` вызывающей стороной под ключами `title`/`message` до вызова этой функции
 * (см. `DesignGenпровайдерMessagingService.onMessageReceived`), чтобы сохранить единый payload-shape
 * и для явного push-уведомления, и для собранного вручную в форграунде.
 */
fun parsePushPayload(data: Map<String, String>): PushPayload {
    val type = when (data["type"]) {
        "DESIGN_COMPLETED" -> PushType.GENERATION_COMPLETED
        "DESIGN_FAILED" -> PushType.GENERATION_FAILED
        else -> PushType.GENERIC
    }
    return PushPayload(
        type = type,
        taskId = data["taskId"],
        title = data["title"] ?: when (type) {
            PushType.GENERATION_COMPLETED -> "Генерация завершена"
            PushType.GENERATION_FAILED -> "Генерация не удалась"
            else -> "Уведомление"
        },
        body = data["message"] ?: data["error"] ?: "",
    )
}

/** Фабрика, скрывающая платформенные конструкторные зависимости (Context на Android) от Koin DI. */
expect fun createPushNotificationService(): PushNotificationService
