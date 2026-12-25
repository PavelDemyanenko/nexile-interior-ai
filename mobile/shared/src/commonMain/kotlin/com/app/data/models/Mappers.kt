package com.app.data.models

import com.app.domain.models.CartItem
import com.app.domain.models.Design
import com.app.domain.models.DesignResult
import com.app.domain.models.Order
import com.app.domain.models.Preset
import com.app.domain.models.Product
import com.app.data.models.TaskStatus as TaskStatusEnum

/**
 * Extension-функции маппинга Data (DTO) → Domain.
 */

fun GenerationResponse.toDomain(): Design = Design(
    id = generationId,
    taskId = taskId ?: generationId,
    imagePath = (imagePath ?: thumbnailPath ?: "").toFileUrl(),
    thumbnailPath = (thumbnailPath ?: imagePath)?.toFileUrl(),
    presetName = presetName,
    style = style,
    mood = mood,
    roomType = roomType,
    description = description,
    createdAt = createdAt,
    categoryGroup = categoryGroup,
)

fun PresetResponse.toDomain(): Preset = Preset(
    slug = slug,
    name = name,
    style = style,
    description = description,
    colorPalette = colorPalette,
    mood = mood,
    roomType = roomType,
    categoryGroup = categoryGroup,
    imageUrl = imageUrl?.toFileUrl(),
    philosophy = philosophy,
    keyElements = keyElements,
    galleryImages = galleryImages.map { it.toFileUrl() },
    premium = premium,
    usageCount = usageCount ?: 0,
)

fun ProductResponse.toDomain(): Product = Product(
    id = productId,
    name = name,
    category = category ?: "",
    style = style,
    color = color,
    material = material,
    price = price,
    imageUrl = imageUrl?.toFileUrl(),
    purchaseUrl = purchaseUrl,
    inStock = inStock ?: true,
    description = description,
)

fun SuggestedProduct.toDomain(): Product = Product(
    id = productId,
    name = name,
    category = category ?: "",
    style = style,
    color = color,
    material = material,
    price = price,
    imageUrl = imageUrl?.toFileUrl(),
    purchaseUrl = purchaseUrl,
    inStock = inStock ?: true,
    visibleInImage = visibleInImage,
)

fun OrderItemResponse.toCartItem(imageUrl: String? = null): CartItem = CartItem(
    productId = productId,
    productName = productName,
    quantity = quantity,
    price = price ?: subtotal?.let { it / quantity.coerceAtLeast(1) } ?: 0.0,
    imageUrl = imageUrl,
)

fun OrderResponse.toDomain(): Order = Order(
    orderId = orderId,
    status = OrderStatus.fromCode(status) ?: OrderStatus.PENDING,
    items = items.map { it.toCartItem() },
    totalAmount = totalAmount ?: 0.0,
    shippingAddress = shippingAddress,
    createdAt = createdAt,
)

fun DesignResponse.toResult(): DesignResult = DesignResult(
    taskId = taskId,
    status = TaskStatusEnum.valueOf(status),
    progress = progress,
    presetName = presetName,
    style = style,
    mood = mood,
    roomType = roomType,
    colorPalette = colorPalette,
    keyElements = keyElements,
    description = description,
    finalImagePath = finalImagePath?.toFileUrl(),
    originalImagePath = originalImagePath?.toFileUrl(),
    // distinctBy id: the backend can suggest the same product twice - once named explicitly in
    // the LLM's own JSON response, once via separate anchor/context RAG matching - and
    // ResultScreen's LazyRow keys items by id, which crashes (IllegalArgumentException: Key
    // "..." was already used) on a duplicate rather than silently rendering it twice.
    products = suggestedProducts.map { it.toDomain() }.distinctBy { it.id },
    mode = effectiveMode ?: requestedMode,
    error = error,
    errorCode = errorCode,
)

fun String.toFileUrl(): String {
    return if (startsWith("http://") || startsWith("https://")) {
        this
    } else {
        "${com.app.data.network.ApiConfig.baseUrl}/api/v1/files/$this"
    }
}
