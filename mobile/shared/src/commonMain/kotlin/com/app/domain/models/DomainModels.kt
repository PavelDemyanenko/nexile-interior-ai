package com.app.domain.models

import com.app.data.models.GenerationMode
import com.app.data.models.OrderStatus
import com.app.data.models.Resolution
import com.app.data.models.TaskStatus

/**
 * Domain-модель завершённой генерации (элемент галереи).
 * Упрощённое представление [com.app.data.models.GenerationResponse] для UI.
 */
data class Design(
    val id: String,
    val taskId: String,
    val imagePath: String,
    val thumbnailPath: String?,
    val presetName: String?,
    val style: String?,
    val mood: String?,
    val roomType: String?,
    val description: String?,
    val createdAt: String?,
    val categoryGroup: String?,
)

/**
 * Готовый результат генерации с рекомендованными товарами.
 */
data class DesignResult(
    val taskId: String,
    val status: TaskStatus,
    val progress: Int,
    val presetName: String?,
    val style: String?,
    val mood: String?,
    val roomType: String?,
    val colorPalette: List<String>,
    val keyElements: List<String>,
    val description: String?,
    val finalImagePath: String?,
    val originalImagePath: String?,
    val products: List<Product>,
    val mode: GenerationMode?,
    val error: String?,
    val errorCode: String?,
)

/**
 * Выбранный пресет (стиль) для генерации.
 */
data class Preset(
    val slug: String,
    val name: String,
    val style: String,
    val description: String?,
    val colorPalette: List<String>,
    val mood: String?,
    val roomType: String?,
    val categoryGroup: String?,
    val imageUrl: String?,
    val philosophy: String?,
    val keyElements: List<String>,
    val galleryImages: List<String>,
    val premium: Boolean,
    val usageCount: Int,
)

/**
 * Товар для корзины/каталога.
 */
data class Product(
    val id: String,
    val name: String,
    val category: String,
    val style: String?,
    val color: String? = null,
    val material: String? = null,
    val price: Double?,
    val imageUrl: String?,
    val purchaseUrl: String?,
    val inStock: Boolean,
    val description: String? = null,
    /** Для результата генерации: true - виден на картинке, false - рекомендация, null - не определялось. */
    val visibleInImage: Boolean? = null,
)

/**
 * Позиция корзины.
 */
data class CartItem(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val price: Double,
    val imageUrl: String? = null,
)

/**
 * Заказ.
 */
data class Order(
    val orderId: String,
    val status: OrderStatus,
    val items: List<CartItem>,
    val totalAmount: Double,
    val shippingAddress: String?,
    val createdAt: String?,
)

/**
 * Параметры генерации, собираемые пользователем на экранах flow.
 */
data class GenerationParams(
    val imagePath: String,
    val presetSlug: String?,
    val customPrompt: String?,
    val resolution: Resolution,
    val mode: GenerationMode,
)
