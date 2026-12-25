package com.app.domain.repository

import com.app.domain.models.Design
import com.app.domain.models.DesignResult
import com.app.domain.models.Preset
import com.app.data.models.DesignRequest
import com.app.data.models.GenerationMode
import com.app.data.models.Resolution
import com.app.data.models.TaskStatusResponse

/** Репозиторий генерации дизайна и галереи. */
interface DesignRepository {
    suspend fun generate(
        imagePath: String,
        presetSlug: String?,
        customPrompt: String?,
        resolution: Resolution,
        mode: GenerationMode,
    ): DesignResult
    suspend fun getTaskStatus(taskId: String): TaskStatusResponse
    suspend fun getTask(taskId: String): DesignResult
    suspend fun getHistory(page: Int = 0, size: Int = 20): List<Design>
    suspend fun getGeneration(generationId: String): Design
    suspend fun deleteGeneration(generationId: String)
    suspend fun boostTask(taskId: String)
    suspend fun sendProductList(taskId: String, email: String?)
}

/** Репозиторий пресетов (стилей интерьера). */
interface PresetRepository {
    suspend fun getPresets(page: Int = 0, size: Int = 20): List<Preset>
    suspend fun getAllPresets(): List<Preset>
    suspend fun getPopularPresets(size: Int = 20): List<Preset>
    suspend fun getPreset(slug: String): Preset
    suspend fun searchPresets(query: String): List<Preset>
    suspend fun getPresetsByStyle(style: String): List<Preset>
    suspend fun getCategories(): List<String>
    suspend fun getPresetsByCategory(categoryGroup: String): List<Preset>
}

/** Репозиторий товаров маркетплейса. */
interface ProductRepository {
    suspend fun getProducts(page: Int = 0, size: Int = 20): List<com.app.domain.models.Product>
    suspend fun getProduct(productId: String): com.app.domain.models.Product
    suspend fun searchProducts(keyword: String): List<com.app.domain.models.Product>
    suspend fun getPopularProducts(size: Int = 10): List<com.app.domain.models.Product>
    suspend fun filterProducts(category: String?, minPrice: Double?, maxPrice: Double?): List<com.app.domain.models.Product>
}

/** Репозиторий уведомлений. */
interface NotificationRepository {
    /** Общий кэшированный счётчик непрочитанных — тот же источник для Profile и нижней навигации. */
    val unreadCount: kotlinx.coroutines.flow.StateFlow<Long?>
    suspend fun getNotifications(page: Int = 0, size: Int = 20): List<com.app.data.models.NotificationResponse>
    suspend fun getUnreadCount(): Long
    suspend fun markRead(notificationId: String)
    suspend fun markAllRead()
}
