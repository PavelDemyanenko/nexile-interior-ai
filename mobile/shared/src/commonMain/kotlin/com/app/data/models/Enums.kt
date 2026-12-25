package com.app.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Режим генерации интерьера. Backend [com.designgen.domain.model.GenerationMode].
 * Сериализуется как "Fast"/"Relax" (camelCase строка).
 */
@Serializable
enum class GenerationMode(val code: String) {
    @SerialName("Fast") FAST("Fast"),
    @SerialName("Relax") RELAX("Relax");

    companion object {
        fun fromCode(code: String?): GenerationMode? =
            code?.let { c -> entries.firstOrNull { it.code.equals(c, ignoreCase = true) } }
    }
}

/**
 * Реальные константы стоимости генерации, полученные от бэкенда (`GET /design/pricing`,
 * см. [PricingResponse]) — единственный источник этих чисел на клиенте. Значения по умолчанию
 * здесь используются только как фолбэк, пока реальный ответ ещё не загружен/недоступен, и
 * совпадают с дефолтами backend'а (`design.image-generation.cost.*`).
 */
data class GenerationPricing(
    val cost1k: Int = 3,
    val cost2k: Int = 4,
    val cost4k: Int = 5,
    val premiumMultiplier: Double = 1.5,
    val manualSurcharge: Int = 1,
) {
    companion object {
        fun from(response: PricingResponse) = GenerationPricing(
            cost1k = response.cost1k,
            cost2k = response.cost2k,
            cost4k = response.cost4k,
            premiumMultiplier = response.premiumMultiplier,
            manualSurcharge = response.manualSurcharge,
        )
    }
}

fun computeGenerationCost(
    resolution: Resolution,
    mode: GenerationMode,
    premium: Boolean = false,
    pricing: GenerationPricing = GenerationPricing(),
): Int {
    val base = when (resolution) {
        Resolution.RES_1K -> pricing.cost1k
        Resolution.RES_2K -> pricing.cost2k
        Resolution.RES_4K -> pricing.cost4k
    }
    // Эконом (ручная генерация оператором) = база + фиксированная надбавка; Fast = база x2 без надбавки.
    val cost = if (mode == GenerationMode.FAST) {
        base * 2
    } else {
        base + pricing.manualSurcharge
    }
    return if (premium) kotlin.math.ceil(cost * pricing.premiumMultiplier).toInt() else cost
}

/**
 * Разрешение генерации. Backend [com.designgen.domain.model.Resolution].
 * Сериализуется как "1K"/"2K"/"4K".
 */
@Serializable
enum class Resolution(val code: String) {
    @SerialName("1K") RES_1K("1K"),
    @SerialName("2K") RES_2K("2K"),
    @SerialName("4K") RES_4K("4K");

    companion object {
        fun fromCode(code: String?): Resolution? =
            code?.let { c -> entries.firstOrNull { it.code.equals(c, ignoreCase = true) } }
    }
}

/**
 * Статус задачи генерации. Backend [com.designgen.domain.model.TaskStatus].
 * Сериализуется как имя enum'а (PENDING, PROCESSING, RELAX, AWAITING_OPERATOR, COMPLETED, FAILED).
 */
@Serializable
enum class TaskStatus {
    PENDING,
    PROCESSING,
    RELAX,

    /** Бесплатная генерация, ожидающая ручной обработки оператором — не AI. */
    AWAITING_OPERATOR,
    COMPLETED,
    FAILED,
}

/**
 * Тариф подписки. Backend [com.designgen.billing.model.Plan].
 * Сериализуется как имя enum'а (FREE, START, PROFI, STUDIO). FREE - нет платной подписки.
 */
@Serializable
enum class Plan(
    val creditsPerMonth: Int,
    val fastLimit: Int,
    val maxResolution: String,
    val tier: Int,
) {
    FREE(0, 0, "2K", -1),
    START(80, 10, "2K", 0),
    PROFI(300, 150, "2K", 1),
    STUDIO(800, 400, "4K", 2);

    companion object {
        fun fromName(name: String?): Plan? = name?.let { n ->
            entries.firstOrNull { it.name.equals(n, ignoreCase = true) }
        }
    }
}

/**
 * Статус заказа. Строковое поле из [OrderResponse.status].
 */
@Serializable
enum class OrderStatus {
    CART,
    PENDING,
    PROCESSING,
    PAID,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    ;

    companion object {
        fun fromCode(code: String?): OrderStatus? =
            code?.let { c -> entries.firstOrNull { it.name.equals(c, ignoreCase = true) } }
    }
}

/**
 * Тип транзакции кредитов.
 */
@Serializable
enum class TransactionType { SPEND, REFUND, PURCHASE, GRANT }

/**
 * Роль пользователя.
 */
@Serializable
enum class Role { USER, PREMIUM, ADMIN }
