package com.app.data.network

import com.app.data.models.AuthResponse
import com.app.data.models.CreditBalanceResponse
import com.app.data.models.DesignRequest
import com.app.data.models.DesignResponse
import com.app.data.models.GenerationResponse
import com.app.data.models.LoginRequest
import com.app.data.models.ManualEligibilityResponse
import com.app.data.models.ManualGenerationRequest
import com.app.data.models.ManualGenerationResponse
import com.app.data.models.NotificationResponse
import com.app.data.models.OrderRequest
import com.app.data.models.OrderResponse
import com.app.data.models.Page
import com.app.data.models.PasswordResetConfirmRequest
import com.app.data.models.PasswordResetRequest
import com.app.data.models.PresetResponse
import com.app.data.models.PricingResponse
import com.app.data.models.ProductResponse
import com.app.data.models.PurchaseCreditsRequest
import com.app.data.models.PurchaseCreditsResponse
import com.app.data.models.RegisterRequest
import com.app.data.models.PurchaseResultResponse
import com.app.data.models.SubscriptionResponse
import com.app.data.models.TaskStatusResponse
import com.app.data.models.UnreadCountResponse
import com.app.data.models.UpdateProfileRequest
import com.app.data.models.UpgradePlanRequest
import com.app.data.models.UploadResponse
import com.app.data.models.UsageStatsResponse
import com.app.data.models.UserProfileResponse

/**
 * Сетевой контракт Interior AI. Все suspend-функции соответствуют эндпоинтам бэкенда (57 REST + WS).
 * Базовый URL и префикс `/api/v1` берутся из [ApiConfig].
 */
interface ApiService {
    // ---- Auth ----
    suspend fun register(req: RegisterRequest): AuthResponse
    suspend fun login(req: LoginRequest): AuthResponse
    suspend fun guest(): AuthResponse
    suspend fun refreshToken(refreshToken: String): AuthResponse
    suspend fun logout(refreshToken: String)
    suspend fun logoutAll()
    suspend fun deleteAccount()
    suspend fun requestPasswordReset(req: PasswordResetRequest)
    suspend fun confirmPasswordReset(req: PasswordResetConfirmRequest)

    // ---- Design ----
    suspend fun generateDesign(req: DesignRequest): DesignResponse
    suspend fun getPricing(): PricingResponse
    suspend fun getTaskStatus(taskId: String): TaskStatusResponse
    suspend fun getTask(taskId: String): DesignResponse
    suspend fun getDesignHistory(page: Int, size: Int): Page<GenerationResponse>
    suspend fun getGeneration(generationId: String): GenerationResponse
    suspend fun deleteGeneration(generationId: String)
    suspend fun boostTask(taskId: String)
    suspend fun getFreeManualGenerationEligibility(): ManualEligibilityResponse
    suspend fun generateFreeManual(req: ManualGenerationRequest): ManualGenerationResponse
    suspend fun generateManual(req: ManualGenerationRequest): ManualGenerationResponse

    // ---- Presets ----
    suspend fun getPresets(page: Int, size: Int): Page<PresetResponse>
    suspend fun getAllPresets(): List<PresetResponse>
    suspend fun getPreset(slug: String): PresetResponse
    suspend fun searchPresets(q: String): List<PresetResponse>
    suspend fun getPresetsByStyle(style: String): List<PresetResponse>
    suspend fun getPopularPresets(size: Int): List<PresetResponse>
    suspend fun getPresetCategories(): List<String>
    suspend fun getPresetsByCategory(categoryGroup: String): List<PresetResponse>

    // ---- Products ----
    suspend fun getProducts(page: Int, size: Int): Page<ProductResponse>
    suspend fun getProduct(productId: String): ProductResponse
    suspend fun searchProducts(keyword: String): List<ProductResponse>
    suspend fun getProductsByCategory(category: String): List<ProductResponse>
    suspend fun getProductsByStyle(style: String): List<ProductResponse>
    suspend fun getPopularProducts(size: Int): List<ProductResponse>
    suspend fun filterProducts(category: String?, minPrice: Double?, maxPrice: Double?): List<ProductResponse>
    suspend fun sendProductList(taskId: String, email: String?)

    // ---- Orders ----
    suspend fun createOrder(req: OrderRequest): OrderResponse
    suspend fun createCartFromTask(taskId: String): OrderResponse
    suspend fun addOrderItem(orderId: String, item: com.app.data.models.OrderItemRequest): OrderResponse
    suspend fun removeOrderItem(orderId: String, itemId: String): OrderResponse
    suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int): OrderResponse
    suspend fun checkoutOrder(orderId: String): OrderResponse
    suspend fun getOrders(page: Int, size: Int): Page<OrderResponse>
    suspend fun getOrder(orderId: String): OrderResponse
    suspend fun getCartByTask(taskId: String): OrderResponse?
    suspend fun payOrder(orderId: String): OrderResponse
    suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?): OrderResponse
    suspend fun cancelOrder(orderId: String)

    // ---- Credits & Subscription ----
    suspend fun getCreditBalance(): CreditBalanceResponse
    suspend fun purchaseCredits(req: PurchaseCreditsRequest): PurchaseCreditsResponse
    suspend fun getSubscription(): SubscriptionResponse
    suspend fun upgradePlan(req: UpgradePlanRequest): SubscriptionResponse
    suspend fun downgradePlan(req: UpgradePlanRequest): SubscriptionResponse
    suspend fun getUsageStats(): UsageStatsResponse
    suspend fun confirmPurchase(invoiceId: String): PurchaseResultResponse

    // ---- Notifications ----
    suspend fun getNotifications(page: Int, size: Int): Page<NotificationResponse>
    suspend fun getUnreadCount(): UnreadCountResponse
    suspend fun markNotificationRead(notificationId: String)
    suspend fun markAllNotificationsRead()

    // ---- User ----
    suspend fun getMyProfile(): UserProfileResponse
    suspend fun updateMyProfile(req: UpdateProfileRequest): UserProfileResponse

    // ---- Push devices ----
    suspend fun registerDevice(token: String, platform: String)
    suspend fun unregisterDevice(token: String)

    // ---- Uploads ----
    suspend fun uploadFile(bytes: ByteArray, contentType: String, fileName: String): UploadResponse
}
