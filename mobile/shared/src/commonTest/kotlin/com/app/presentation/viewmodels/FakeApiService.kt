package com.app.presentation.viewmodels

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
import com.app.data.network.ApiService

class FakeApiService : ApiService {
    var uploadResult: UploadResponse = UploadResponse(imagePath = "test/path.jpg")
    var uploadException: Throwable? = null
    var lastUploadedBytes: ByteArray? = null

    var confirmPurchaseResult: PurchaseResultResponse = PurchaseResultResponse()
    var confirmPurchaseException: Throwable? = null
    var lastConfirmedInvoiceId: String? = null

    var generateManualResult: ManualGenerationResponse = ManualGenerationResponse(taskId = "manual-task", status = "AWAITING_OPERATOR")
    var generateManualException: Throwable? = null
    var lastGenerateManualRequest: ManualGenerationRequest? = null

    override suspend fun uploadFile(bytes: ByteArray, contentType: String, fileName: String): UploadResponse {
        uploadException?.let { throw it }
        lastUploadedBytes = bytes
        return uploadResult
    }

    override suspend fun register(req: RegisterRequest) = throw NotImplementedError()
    override suspend fun login(req: LoginRequest) = throw NotImplementedError()
    override suspend fun guest() = throw NotImplementedError()
    override suspend fun refreshToken(refreshToken: String) = throw NotImplementedError()
    override suspend fun logout(refreshToken: String) {}
    override suspend fun logoutAll() {}
    override suspend fun deleteAccount() {}
    override suspend fun requestPasswordReset(req: PasswordResetRequest) {}
    override suspend fun confirmPasswordReset(req: PasswordResetConfirmRequest) {}
    override suspend fun generateDesign(req: DesignRequest): DesignResponse = throw NotImplementedError()
    override suspend fun getPricing(): com.app.data.models.PricingResponse = com.app.data.models.PricingResponse()
    override suspend fun getTaskStatus(taskId: String): TaskStatusResponse = throw NotImplementedError()
    override suspend fun getTask(taskId: String): DesignResponse = throw NotImplementedError()
    override suspend fun getDesignHistory(page: Int, size: Int): Page<GenerationResponse> = throw NotImplementedError()
    override suspend fun getGeneration(generationId: String): GenerationResponse = throw NotImplementedError()
    override suspend fun deleteGeneration(generationId: String) {}
    override suspend fun boostTask(taskId: String) {}
    override suspend fun getPresets(page: Int, size: Int): Page<PresetResponse> = throw NotImplementedError()
    override suspend fun getAllPresets(): List<PresetResponse> = throw NotImplementedError()
    override suspend fun getPreset(slug: String): PresetResponse = throw NotImplementedError()
    override suspend fun searchPresets(q: String): List<PresetResponse> = throw NotImplementedError()
    override suspend fun getPresetsByStyle(style: String): List<PresetResponse> = throw NotImplementedError()
    override suspend fun getPopularPresets(size: Int): List<PresetResponse> = throw NotImplementedError()
    override suspend fun getPresetCategories(): List<String> = throw NotImplementedError()
    override suspend fun getPresetsByCategory(categoryGroup: String): List<PresetResponse> = throw NotImplementedError()
    override suspend fun getProducts(page: Int, size: Int): Page<ProductResponse> = throw NotImplementedError()
    override suspend fun getProduct(productId: String): ProductResponse = throw NotImplementedError()
    override suspend fun searchProducts(keyword: String): List<ProductResponse> = throw NotImplementedError()
    override suspend fun getProductsByCategory(category: String): List<ProductResponse> = throw NotImplementedError()
    override suspend fun getProductsByStyle(style: String): List<ProductResponse> = throw NotImplementedError()
    override suspend fun getPopularProducts(size: Int): List<ProductResponse> = throw NotImplementedError()
    override suspend fun filterProducts(category: String?, minPrice: Double?, maxPrice: Double?): List<ProductResponse> = throw NotImplementedError()
    override suspend fun createOrder(req: OrderRequest): OrderResponse = throw NotImplementedError()
    override suspend fun createCartFromTask(taskId: String): OrderResponse = throw NotImplementedError()
    override suspend fun addOrderItem(orderId: String, item: com.app.data.models.OrderItemRequest): OrderResponse = throw NotImplementedError()
    override suspend fun removeOrderItem(orderId: String, itemId: String): OrderResponse = throw NotImplementedError()
    override suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int): OrderResponse = throw NotImplementedError()
    override suspend fun checkoutOrder(orderId: String): OrderResponse = throw NotImplementedError()
    override suspend fun getOrders(page: Int, size: Int): Page<OrderResponse> = throw NotImplementedError()
    override suspend fun getOrder(orderId: String): OrderResponse = throw NotImplementedError()
    override suspend fun getCartByTask(taskId: String): OrderResponse? = null
    override suspend fun payOrder(orderId: String): OrderResponse = throw NotImplementedError()
    override suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?): OrderResponse = throw NotImplementedError()
    override suspend fun cancelOrder(orderId: String) {}
    override suspend fun getCreditBalance(): CreditBalanceResponse = throw NotImplementedError()
    override suspend fun purchaseCredits(req: PurchaseCreditsRequest): PurchaseCreditsResponse = throw NotImplementedError()
    override suspend fun getSubscription(): SubscriptionResponse = throw NotImplementedError()
    override suspend fun upgradePlan(req: UpgradePlanRequest): SubscriptionResponse = throw NotImplementedError()
    override suspend fun downgradePlan(req: UpgradePlanRequest): SubscriptionResponse = throw NotImplementedError()
    override suspend fun getUsageStats(): UsageStatsResponse = throw NotImplementedError()
    override suspend fun confirmPurchase(invoiceId: String): PurchaseResultResponse {
        confirmPurchaseException?.let { throw it }
        lastConfirmedInvoiceId = invoiceId
        return confirmPurchaseResult
    }
    override suspend fun getNotifications(page: Int, size: Int): Page<NotificationResponse> = throw NotImplementedError()
    override suspend fun getUnreadCount(): UnreadCountResponse = throw NotImplementedError()
    override suspend fun markNotificationRead(notificationId: String) {}
    override suspend fun markAllNotificationsRead() {}
    override suspend fun getMyProfile(): UserProfileResponse = throw NotImplementedError()
    override suspend fun updateMyProfile(req: UpdateProfileRequest): UserProfileResponse = throw NotImplementedError()
    override suspend fun registerDevice(token: String, platform: String) {}
    override suspend fun unregisterDevice(token: String) {}
    override suspend fun sendProductList(taskId: String, email: String?) {}
    override suspend fun getFreeManualGenerationEligibility(): ManualEligibilityResponse = throw NotImplementedError()
    override suspend fun generateFreeManual(req: ManualGenerationRequest): ManualGenerationResponse = throw NotImplementedError()
    override suspend fun generateManual(req: ManualGenerationRequest): ManualGenerationResponse {
        generateManualException?.let { throw it }
        lastGenerateManualRequest = req
        return generateManualResult
    }
}
