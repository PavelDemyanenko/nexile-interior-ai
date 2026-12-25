package com.app.data.models

import kotlinx.serialization.Serializable

// ===================== AUTH =====================

/** Ответ аутентификации (register/login/guest/refresh). Backend: AuthResponse. */
@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
    val userId: String,
    val email: String,
    val username: String,
    val roles: List<String> = emptyList(),
)

/** Универсальный ответ с только токенами (refresh). */
@Serializable
data class RefreshResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
)

/** Ответ сброса пароля (anti-enumeration, всегда одинаковый). */
@Serializable
data class PasswordResetStatusResponse(
    val status: String,
    val message: String? = null,
)

// ===================== DESIGN =====================

/**
 * Рекомендованный товар из результата генерации. Backend: SuggestedProduct.
 */
@Serializable
data class SuggestedProduct(
    val productId: String,
    val name: String,
    val category: String? = null,
    val style: String? = null,
    val color: String? = null,
    val material: String? = null,
    val price: Double? = null,
    val imageUrl: String? = null,
    val purchaseUrl: String? = null,
    val inStock: Boolean? = null,
    /** true - товар виден на картинке; false - только рекомендация; null - не определялось (старые задачи). */
    val visibleInImage: Boolean? = null,
)

/**
 * Полный ответ задачи генерации. Backend: DesignResponse.
 * Даты передаются как ISO-строки; [metadata] — произвольная карта (JsonPrimitive).
 */
@Serializable
data class DesignResponse(
    val taskId: String,
    val status: String,
    val presetSlug: String? = null,
    val presetName: String? = null,
    val style: String? = null,
    val mood: String? = null,
    val roomType: String? = null,
    val colorPalette: List<String> = emptyList(),
    val keyElements: List<String> = emptyList(),
    val description: String? = null,
    val finalImagePath: String? = null,
    val originalImagePath: String? = null,
    val processingTimeMs: Long? = null,
    val error: String? = null,
    val errorCode: String? = null,
    val currentStep: Int = 0,
    val totalSteps: Int = 0,
    val progress: Int = 0,
    val startedAt: String? = null,
    val completedAt: String? = null,
    val metadata: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
    val suggestedProducts: List<SuggestedProduct> = emptyList(),
    val requestedMode: GenerationMode? = null,
    val effectiveMode: GenerationMode? = null,
)

/** Лёгкий статус задачи. Backend: TaskStatusResponse. */
@Serializable
data class TaskStatusResponse(
    val taskId: String,
    val status: String,
    val progress: Int = 0,
    val error: String? = null,
    val errorCode: String? = null,
    val finalImagePath: String? = null,
)

/** Backend: ManualEligibilityResponse — учитывает и серверный флаг, и «уже использовано». */
@Serializable
data class ManualEligibilityResponse(
    val available: Boolean,
)

/** Backend: ManualGenerationResponse. */
@Serializable
data class ManualGenerationResponse(
    val taskId: String,
    val status: String,
)

/** Элемент истории генераций (галерея). Backend: GenerationResponse. */
@Serializable
data class GenerationResponse(
    val generationId: String,
    val taskId: String? = null,
    val presetSlug: String? = null,
    val presetName: String? = null,
    val categoryGroup: String? = null,
    val imagePath: String? = null,
    val thumbnailPath: String? = null,
    val style: String? = null,
    val mood: String? = null,
    val roomType: String? = null,
    val description: String? = null,
    val creditsSpent: Int? = null,
    val qualityScore: Double? = null,
    val createdAt: String? = null,
)

// ===================== PRESETS =====================

/** Пресет (стиль интерьера). Backend: PresetResponse. */
@Serializable
data class PresetResponse(
    val id: Long? = null,
    val name: String,
    val slug: String,
    val description: String? = null,
    val prompt: String? = null,
    val negativePrompt: String? = null,
    val removeKeywords: List<String> = emptyList(),
    val style: String,
    val colorPalette: List<String> = emptyList(),
    val mood: String? = null,
    val roomType: String? = null,
    val categoryGroup: String? = null,
    val imageUrl: String? = null,
    val philosophy: String? = null,
    val keyElements: List<String> = emptyList(),
    val galleryImages: List<String> = emptyList(),
    val usageCount: Int? = null,
    val active: Boolean = true,
    val premium: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

// ===================== PRODUCTS =====================

/** Товар маркетплейса. Backend: ProductResponse. */
@Serializable
data class ProductResponse(
    val productId: String,
    val name: String,
    val description: String? = null,
    val category: String,
    val style: String? = null,
    val color: String? = null,
    val material: String? = null,
    val price: Double? = null,
    val imageUrl: String? = null,
    val purchaseUrl: String? = null,
    val relevanceScore: Double? = null,
    val popularity: Int? = null,
    val inStock: Boolean? = null,
    val createdAt: String? = null,
)

// ===================== ORDERS =====================

/** Позиция в заказе (ответ). Backend: OrderItemResponse. */
@Serializable
data class OrderItemResponse(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val price: Double? = null,
    val subtotal: Double? = null,
    val customizations: String? = null,
)

/** Заказ/корзина. Backend: OrderResponse. */
@Serializable
data class OrderResponse(
    val orderId: String,
    val userId: String? = null,
    val taskId: String? = null,
    val items: List<OrderItemResponse> = emptyList(),
    val totalAmount: Double? = null,
    val status: String? = null,
    val shippingAddress: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val paidAt: String? = null,
    val shippedAt: String? = null,
    val deliveredAt: String? = null,
)

// ===================== BILLING =====================

/** Баланс кредитов. Backend: CreditBalanceResponse. */
@Serializable
data class CreditBalanceResponse(
    val userId: String,
    val balance: Int,
)

/** Ответ покупки кредитов. Backend: PurchaseCreditsResponse. */
@Serializable
data class PurchaseCreditsResponse(
    val userId: String,
    val purchased: Int,
    val balance: Int,
)

/** Текущая подписка. Backend: SubscriptionResponse. */
@Serializable
data class SubscriptionResponse(
    val userId: String,
    val plan: String? = null,
    val status: String? = null,
    val creditsPerMonth: Int = 0,
    val creditsUsedThisMonth: Int = 0,
)

/** Результат верификации провайдер-покупки. Backend: PurchaseResultResponse. */
@Serializable
data class PurchaseResultResponse(
    val balance: Int = 0,
    val subscription: SubscriptionResponse? = null,
)

/** Использование квоты в текущем периоде. Backend: UsageStatsResponse. */
@Serializable
data class UsageStatsResponse(
    val plan: String? = null,
    val creditsPerMonth: Int = 0,
    val creditsUsedThisMonth: Int = 0,
    val creditsRemaining: Int = 0,
    val fastLimit: Int = 0,
    val fastGenerationsUsed: Int = 0,
    val fastRemaining: Int = 0,
    val maxResolution: String? = null,
    val status: String? = null,
    val periodEnd: String? = null,
    /** Реальный баланс кошелька (кредиты подписки + пакетов). */
    val walletBalance: Int = 0,
)

/**
 * Реальные константы стоимости генерации (Backend: PricingResponse, GET /design/pricing) -
 * источник правды для [com.app.data.models.computeGenerationCost], чтобы клиент не держал
 * свою копию этих чисел вручную. Только для превью цены - реальное списание всегда считает
 * бэкенд заново в момент генерации.
 */
@Serializable
data class PricingResponse(
    val cost1k: Int = 3,
    val cost2k: Int = 4,
    val cost4k: Int = 5,
    val premiumMultiplier: Double = 1.5,
    val manualSurcharge: Int = 1,
)

// ===================== NOTIFICATIONS =====================

/** Уведомление. Backend: NotificationResponse. */
@Serializable
data class NotificationResponse(
    val notificationId: String,
    val taskId: String? = null,
    val type: String? = null,
    val title: String? = null,
    val message: String? = null,
    val imagePath: String? = null,
    val isRead: Boolean = false,
    val createdAt: String? = null,
)

/** Счётчик непрочитанных уведомлений. */
@Serializable
data class UnreadCountResponse(
    val count: Long,
)

// ===================== USER =====================

/** Профиль пользователя. Backend: UserProfileResponse. */
@Serializable
data class UserProfileResponse(
    val userId: String,
    val email: String,
    val username: String,
    val firstName: String? = null,
    val lastName: String? = null,
    val phoneNumber: String? = null,
    val roles: Set<String> = emptySet(),
    val emailVerified: Boolean = false,
    val active: Boolean = true,
    val emailNotificationsEnabled: Boolean? = null,
    val marketingEmailsEnabled: Boolean? = null,
    val pushNotificationsEnabled: Boolean? = null,
    val createdAt: String? = null,
    val lastLoginAt: String? = null,
)

// ===================== SYSTEM =====================

/** Стандартный ответ об ошибке. Backend: ErrorResponse. */
@Serializable
data class ErrorResponse(
    val message: String? = null,
    val code: String? = null,
    val status: Int? = null,
    val timestamp: String? = null,
    val path: String? = null,
)

/** Сообщение WebSocket /ws/progress (real-time прогресс генерации). */
@Serializable
data class ProgressMessage(
    val taskId: String,
    val status: String,
    val progress: Int = 0,
    val message: String? = null,
    val finalImagePath: String? = null,
    val error: String? = null,
    val timestamp: Long = 0,
)

/** Ответ POST /api/v1/uploads — S3 key + presigned URL. */
@Serializable
data class UploadResponse(
    val imagePath: String,
    val url: String? = null,
)
