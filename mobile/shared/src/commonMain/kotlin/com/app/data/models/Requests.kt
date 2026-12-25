package com.app.data.models

import kotlinx.serialization.Serializable

// ===================== AUTH =====================

/** Запрос регистрации. Backend: RegisterRequest. */
@Serializable
data class RegisterRequest(
    val email: String,
    val username: String,
    val password: String,
    val firstName: String? = null,
    val lastName: String? = null,
)

/** Запрос входа. Backend: LoginRequest. */
@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

/** Запрос обновления токена. Backend: RefreshTokenRequest. */
@Serializable
data class RefreshTokenRequest(
    val refreshToken: String,
)

/** Запрос сброса пароля (этап 1 — email). Backend: PasswordResetRequest. */
@Serializable
data class PasswordResetRequest(
    val email: String,
)

/** Запрос подтверждения сброса пароля. Backend: PasswordResetConfirmRequest. */
@Serializable
data class PasswordResetConfirmRequest(
    val resetToken: String,
    val newPassword: String,
)

// ===================== DESIGN =====================

/**
 * Запрос генерации дизайна. Backend: DesignRequest.
 * [imagePath] — путь к уже загруженному в S3 файлу (предзагрузка отдельным шагом).
 */
@Serializable
data class DesignRequest(
    val imagePath: String,
    val customPrompt: String? = null,
    val presetSlug: String? = null,
    val resolution: Resolution? = null,
    val mode: GenerationMode? = null,
)

/**
 * Заявка на генерацию, которую вручную выполнит оператор — бесплатную (0 CR, [resolution]
 * игнорируется, фиксирован 1K на бэкенде) или платную ([resolution] определяет цену).
 * Backend: ManualGenerationRequest.
 */
@Serializable
data class ManualGenerationRequest(
    val imagePath: String,
    val presetSlug: String? = null,
    val customPrompt: String? = null,
    val resolution: Resolution? = null,
)

// ===================== ORDERS =====================

/** Позиция в заказе (запрос). Backend: OrderItemRequest. */
@Serializable
data class OrderItemRequest(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val price: Double,
    val customizations: String? = null,
)

/** Создание заказа. Backend: OrderRequest. */
@Serializable
data class OrderRequest(
    val taskId: String,
    val items: List<OrderItemRequest>,
    val shippingAddress: String? = null,
    val notes: String? = null,
)

// ===================== PRESETS =====================

/** Создание/обновление пресета (ADMIN). Backend: PresetRequest. */
@Serializable
data class PresetRequest(
    val name: String,
    val slug: String,
    val description: String? = null,
    val prompt: String,
    val negativePrompt: String? = null,
    val removeKeywords: List<String>? = null,
    val style: String,
    val colorPalette: List<String>? = null,
    val mood: String? = null,
    val roomType: String? = null,
    val premium: Boolean? = null,
)

// ===================== USER =====================

/** Обновление профиля. Backend: UpdateProfileRequest. */
@Serializable
data class UpdateProfileRequest(
    val username: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val phoneNumber: String? = null,
    val emailNotificationsEnabled: Boolean? = null,
    val marketingEmailsEnabled: Boolean? = null,
    val pushNotificationsEnabled: Boolean? = null,
)

// ===================== PUSH =====================

/** Регистрация устройства для push. Backend: RegisterDeviceRequest. */
@Serializable
data class RegisterDeviceRequest(
    val token: String,
    val platform: String,
)

// ===================== BILLING =====================

/** Покупка кредитов. Backend: PurchaseCreditsRequest. */
@Serializable
data class PurchaseCreditsRequest(
    val amount: Int,
    val description: String? = null,
)

/** Смена тарифа (upgrade/downgrade). Backend: UpgradePlanRequest. */
@Serializable
data class UpgradePlanRequest(
    val planName: String,
)

/** Подтверждение провайдер-покупки. Backend: ConfirmPurchaseRequest. */
@Serializable
data class ConfirmPurchaseRequest(
    val invoiceId: String,
)
